package com.cool.modules.xhs.service.impl;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.publics.xiaohongshu.XhsApiUtil;
import com.cool.modules.general.entity.TokenEntity;
import com.cool.modules.general.service.TokenService;
import com.cool.modules.xhs.entity.SelfEntity;
import com.cool.modules.xhs.entity.UserEntity;
import com.cool.modules.xhs.mapper.SelfMapper;
import com.cool.modules.xhs.service.SelfService;
import com.cool.modules.xhs.service.UserService;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * 小红书-子账户操作记录同步
 * 支持乘风/聚光平台
 *
 * 版本说明：
 * - 不使用并发，一个账户一个账户顺序请求（最稳）
 * - 不新建进度表（直接用 self 表中的 operateTime 推断）
 * - 自动按 operateTime 推断已同步日期（断点续跑）
 * - 全量同步按日期循环，每天循环所有子账户
 * - 程序中断后自动续跑
 * - 日志只保留：按天进度、每天总新增、失败详情
 */
@Service
public class SelfServiceImpl extends BaseServiceImpl<SelfMapper, SelfEntity> implements SelfService {

    private static final Logger log = LoggerFactory.getLogger(SelfServiceImpl.class);


    private static final LocalDate SELF_ACTIVE_START_DATE = LocalDate.of(2026, 1, 1);

    @Resource
    private UserService userService;

    @Resource
    private TokenService tokenService;

    private boolean isFixMode = false;



    /**
     * 触发频控后自动刷新乘风 token
     */
    private String refreshChengfengToken() {
        try {
            log.warn("【Token刷新】触发频控，直接调用 Service 刷新乘风 token...");

            // ⭐ 直接调用 Service 方法，不走 HTTP 也不用 header
            tokenService.xhsGetChengfengToken();

            // 读取新 token
            TokenEntity cfToken = tokenService.list().stream()
                    .filter(t -> "xhs-access-token-chengfeng".equals(t.getTokenType()))
                    .findFirst()
                    .orElseThrow(() -> new RuntimeException("刷新后仍未找到乘风 Token"));

            log.warn("【Token刷新】刷新成功，新 token 已生效。");

            return cfToken.getAccessToken();

        } catch (Exception e) {
            log.error("【Token刷新失败】自动刷新乘风 token 失败：{}", e.getMessage(), e);
            throw new RuntimeException("Token 刷新失败：" + e.getMessage());
        }
    }


    /**
     * 仅用于补漏模式：触发 300013 时自动刷新 token 并重试
     */
    private JSONObject fetchChengfengForFix(
            String token,
            String vSellerId,
            int pageNum,
            int pageSize,
            String dayStr,
            String logPrefix
    ) {
        String currentToken = token;

        for (int retry = 1; retry <= 3; retry++) {

            JSONObject resp = XhsApiUtil.fetchChengfengPage(
                    currentToken, vSellerId, pageNum, pageSize, dayStr, dayStr
            );

            if (resp == null) {
                log.error("【乘风补漏】{} 返回 null，重试 {}", logPrefix, retry);
                continue;
            }

            boolean success = resp.getBooleanValue("success");
            int code = resp.getIntValue("code");

            if (success) return resp;

            // ⭐ 仅补漏时处理频控
            if (code == 300013) {
                log.warn("【乘风补漏-频控】{} 出现 300013 → 自动刷新 Token", logPrefix);

                // 自动刷新 token
                currentToken = refreshChengfengToken();
                continue; // 换新 token 重试当前页
            }

            // 其他错误返回给上层处理
            return resp;
        }

        log.error("【乘风补漏】{} 连续 3 次失败，放弃本次请求", logPrefix);
        return null;
    }






    /**
     * 根据日期计算所属双月区间，如：
     * 1/2 月 → 1-2
     * 3/4 月 → 3-4
     * 9/10 月 → 9-10
     */
    private String getBiMonth(LocalDate date) {
        int month = date.getMonthValue();
        int start = (month % 2 == 0) ? month - 1 : month;
        int end = start + 1;
        return start + "-" + end;
    }


    // ==========================================================
    // 公共：获取平台最后同步到的日期（不建新表）
    // ==========================================================

    /**
     * 从 self 表中找到某个平台最新的 operateTime，截取 yyyy-MM-dd 作为最后同步日期。
     *
     * @param platform 平台名称："乘风" / "聚光"
     * @return 最后同步到哪一天；若没有数据，返回 null
     */
    private LocalDate getLastSyncDate(String platform) {

        SelfEntity last = this.queryChain()
                .eq(SelfEntity::getPlatform, platform)
                .orderBy(SelfEntity::getOperateTime, false) // false = DESC，取最新的一条
                .limit(1)
                .one();

        if (last == null || last.getOperateTime() == null) {
            return null; // 没有数据，说明从未同步过
        }

        // operateTime 形如：2026-01-15 15:27:15
        String day = last.getOperateTime().substring(0, 10);
        return LocalDate.parse(day);
    }


    // ==========================================================
    // ① 乘风平台 · 全量 / 昨日同步
    // ==========================================================

    @Override
    public int syncAllChengfengRecords() {

        LocalDate fullStart = SELF_ACTIVE_START_DATE;
        LocalDate last = getLastSyncDate("乘风");

        LocalDate start = (last == null) ? fullStart : last.plusDays(1);
        LocalDate end = LocalDate.now().minusDays(1);

        log.info("【乘风】全量同步启动：start={} end={} last={}", start, end, last);

        int total = syncChengfengByDay(start, end);

        log.info("【乘风】全量同步结束，总新增 {}", total);
        return total;
    }

    @Override
    public int syncYesterdayChengfengRecords() {

        LocalDate day = LocalDate.now().minusDays(1);

        log.info("【乘风】昨日同步启动：{}", day);

        int total = syncChengfengByDay(day, day);

        log.info("【乘风】昨日同步结束：{} 新增 {}", day, total);
        return total;
    }

    @Override
    public int syncChengfengByRange(LocalDate start, LocalDate end) {

        if (start.isAfter(end)) {
            log.warn("【乘风·区间补拉】非法区间：start={} > end={}", start, end);
            return 0;
        }

        log.warn("【乘风·区间补拉】开始：{} 至 {}", start, end);

        int totalInsert = 0;

        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            totalInsert += syncOneDayChengfeng(day);
        }

        log.warn("【乘风·区间补拉】完成：{} 条记录新增", totalInsert);
        return totalInsert;
    }

    @Override
    public int syncJuguangByRange(LocalDate start, LocalDate end) {

        if (start.isAfter(end)) {
            log.warn("【聚光·区间补拉】非法区间：start={} > end={}", start, end);
            return 0;
        }

        log.warn("【聚光·区间补拉】开始：{} 至 {}", start, end);

        int totalInsert = 0;

        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            totalInsert += syncOneDayJuguang(day);
        }

        log.warn("【聚光·区间补拉】完成：{} 条记录新增", totalInsert);
        return totalInsert;
    }




    // ==========================================================
    // ② 乘风平台 · 按日期循环（顺序执行）
    // ==========================================================

    /**
     * 在 [start, end] 区间内按天循环同步：
     * - 每天顺序处理所有子账户
     * - 打印：第几天 / 总天数 + 剩余天数 + 每天新增条数
     */
    private int syncChengfengByDay(LocalDate start, LocalDate end) {

        if (start.isAfter(end)) {
            log.warn("【乘风】同步区间非法，start > end，直接返回。start={} end={}", start, end);
            return 0;
        }

        long totalDays = ChronoUnit.DAYS.between(start, end) + 1;
        long index = 1;

        int totalInsert = 0;

        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {

            long leftDays = totalDays - index;

            log.info("【乘风】进度：第 {}/{} 天（剩余 {} 天），当前日期：{}",
                    index, totalDays, leftDays, day);

            int cnt = syncOneDayChengfeng(day);
            totalInsert += cnt;

            log.info("【乘风】日期 {} 同步完成，当日新增 {} 条，总累计 {} 条", day, cnt, totalInsert);

            index++;
        }

        log.info("【乘风】全部日期同步完成，总新增 {} 条。", totalInsert);
        return totalInsert;
    }


    // ==========================================================
    // ③ 单日同步 · 乘风（顺序：一个账户一个账户来）
    // ==========================================================

    /**
     * 同步某一天的乘风操作记录：
     * - 不并发，顺序遍历所有子账户
     * - 每个账户内部再分页请求
     * - 新增：根据 biMonthConsumeStatus 判断是否需要拉取该日数据
     */
    private int syncOneDayChengfeng(LocalDate day) {

        log.info("【乘风】开始同步日期：{}", day);

        TokenEntity cfToken = tokenService.list().stream()
                .filter(t -> "xhs-access-token-chengfeng".equals(t.getTokenType()))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("未找到乘风 Token（tokenType = xhs-access-token-chengfeng）"));

        String token = cfToken.getAccessToken();

        List<UserEntity> accounts = userService.list();
        if (accounts == null || accounts.isEmpty()) {
            log.warn("【乘风】无可用子账户，日期 {} 直接返回。", day);
            return 0;
        }

        int totalInsert = 0;

        // 当天所在的双月，比如 2025-09-01 → "9-10"
        String biMonth = getBiMonth(day);

        for (UserEntity acc : accounts) {

            String vSellerId = acc.getVirtualSellerId();
            if (vSellerId == null || vSellerId.isEmpty()) {
                log.debug("【乘风】账户 {} 虚拟卖家ID为空，跳过。", acc.getCompanyName());
                continue;
            }

            // === 新增：根据用户的双月消耗标记进行筛选 ===
            String consumeJson = acc.getBiMonthConsumeStatus();

            // 无任何双月有消耗 → 不需要拉任何日数据
            if (consumeJson == null || consumeJson.isEmpty()) {
                log.debug("【乘风-跳过】账户 {}({}) 无双月消耗配置，跳过 {} 双月。",
                        acc.getCompanyName(), vSellerId, biMonth);
                continue;
            }

            // JSON 数组形式：["5-6","9-10"]
            List<String> consumedMonths = new ArrayList<>();
            try {
                consumedMonths = JSONArray.parseArray(consumeJson, String.class);
            } catch (Exception e) {
                log.warn("【乘风】账户 {}({}) biMonthConsumeStatus 解析失败：{}，原值={}",
                        acc.getCompanyName(), vSellerId, e.getMessage(), consumeJson);
            }

            // 本双月不在用户的消耗列表中 → 直接跳过
            if (consumedMonths == null || !consumedMonths.contains(biMonth)) {
                log.debug("【乘风-跳过】账户 {}({}) 在双月 {} 无消耗记录，跳过该日 {}。",
                        acc.getCompanyName(), vSellerId, biMonth, day);
                continue;
            }

            try {
                int cnt = syncOneChengfengAccount(acc, token, day);
                totalInsert += cnt;
            } catch (Exception e) {
                log.error("【乘风】账户 {}({}) 在日期 {} 同步失败：{}",
                        acc.getCompanyName(), vSellerId, day, e.getMessage(), e);
            }
        }

        log.info("【乘风】日期 {} 同步结束，总新增 {} 条", day, totalInsert);
        return totalInsert;
    }

    /**
     * 同步某一天的某个乘风子账户（顺序调用）
     */
    private int syncOneChengfengAccount(UserEntity acc, String token, LocalDate day) {

        String vSellerId = acc.getVirtualSellerId();
        String dayStr = day.toString();

        // 账号级日志降为 debug，不刷屏
        log.debug("【乘风】账户 {}({}) 日期 {} 开始同步……", acc.getCompanyName(), vSellerId, dayStr);

        JSONObject first = isFixMode
                ? fetchChengfengForFix(token, vSellerId, 1, 50, dayStr,
                "补漏 账户=" + acc.getCompanyName() + "(" + vSellerId + "), 日期=" + dayStr + ", 第1页")
                : XhsApiUtil.fetchChengfengPage(token, vSellerId, 1, 50, dayStr, dayStr);



// === 新增：统一错误检查 ===
        if (first == null) {
            log.error("【乘风异常】账户 {}({}) 日期 {} 第 1 页：返回 null",
                    acc.getCompanyName(), vSellerId, dayStr);
            return 0;
        }

        if (!first.getBooleanValue("success")) {
            log.error("【乘风异常】账户 {}({}) 日期 {} 第 1 页：success=false, 响应={}",
                    acc.getCompanyName(), vSellerId, dayStr, first.toJSONString());
            return 0;
        }

        JSONObject data = first.getJSONObject("data");
        if (data == null) {
            log.error("【乘风异常】账户 {}({}) 日期 {} 第 1 页：data=null, 响应={}",
                    acc.getCompanyName(), vSellerId, dayStr, first.toJSONString());
            return 0;
        }


        int total = data.getIntValue("total");
        int pageSize = data.getIntValue("pageSize");
        if (pageSize <= 0) pageSize = 50;

        int totalPages = (int) Math.ceil(total * 1.0 / pageSize);

        log.debug("【乘风】账户 {}({}) 日期 {} 预计处理 {} 条，{} 页",
                acc.getCompanyName(), vSellerId, dayStr, total, totalPages);

        int insertCount = 0;

        // 第一页
        insertCount += saveChengfengRecords(data.getJSONArray("list"), acc, dayStr);

        // 第 2 ~ N 页（顺序请求）
        for (int p = 2; p <= totalPages; p++) {

            JSONObject pageJson = isFixMode
                    ? fetchChengfengForFix(
                    token, vSellerId, p, pageSize, dayStr,
                    "补漏 账户=" + acc.getCompanyName() + "(" + vSellerId + "), 日期=" + dayStr + ", 第" + p + "页"
            )
                    : XhsApiUtil.fetchChengfengPage(
                    token, vSellerId, p, pageSize, dayStr, dayStr
            );



            if (pageJson == null) {
                log.error("【乘风异常】账户 {}({}) 日期 {} 第 {} 页：返回 null",
                        acc.getCompanyName(), vSellerId, dayStr, p);
                continue;
            }

            if (!pageJson.getBooleanValue("success")) {
                log.error("【乘风异常】账户 {}({}) 日期 {} 第 {} 页：success=false, 响应={}",
                        acc.getCompanyName(), vSellerId, dayStr, p, pageJson.toJSONString());
                continue;
            }

            JSONObject pdata = pageJson.getJSONObject("data");
            if (pdata == null) {
                log.error("【乘风异常】账户 {}({}) 日期 {} 第 {} 页：data=null, 响应={}",
                        acc.getCompanyName(), vSellerId, dayStr, p, pageJson.toJSONString());
                continue;
            }


            insertCount += saveChengfengRecords(pdata.getJSONArray("list"), acc, dayStr);

            // 稍微睡一下，给对方喘口气
            try {
                Thread.sleep(200L);
            } catch (InterruptedException ignored) {
            }
        }

        log.debug("【乘风】账户 {}({}) 日期 {} 同步完成，新增 {} 条",
                acc.getCompanyName(), vSellerId, dayStr, insertCount);

        return insertCount;
    }


    // ==========================================================
    // ④ 保存乘风记录（只在失败时打日志）
    // ==========================================================

    private int saveChengfengRecords(JSONArray list, UserEntity acc, String dayStr) {

        if (list == null || list.isEmpty()) return 0;

        int cnt = 0;
        int total = list.size();

        for (int i = 0; i < total; i++) {

            JSONObject r = list.getJSONObject(i);

            SelfEntity e = new SelfEntity();
            e.setPlatform("乘风");
            e.setSubAccountId(acc.getVirtualSellerId());
            e.setSubAccountName(acc.getVirtualSellerName());
            e.setAdvertiserName(acc.getCompanyName());
            e.setOperator(r.getString("optAccountName"));
            e.setOperateTime(r.getString("optTime"));
            e.setOperateType(r.getString("optTypeName"));
            e.setOperateObject(r.getString("optObject"));
            e.setIp(r.getString("optIp"));

            try {
                this.add(e);
                cnt++;
            } catch (Exception ex) {
                log.error("【乘风失败】账户={} 日期={} 第 {}/{} 条错误：{} (时间={})",
                        acc.getCompanyName(), dayStr, (i + 1), total,
                        ex.getMessage(), e.getOperateTime());
            }
        }
        return cnt;
    }


    // ==========================================================
    // ⑤ 聚光平台 · 同样顺序执行（无并发）
    // ==========================================================

    @Override
    public int syncAllJuguangRecords() {

        LocalDate fullStart = SELF_ACTIVE_START_DATE;
        LocalDate last = getLastSyncDate("聚光");

        LocalDate start = (last == null) ? fullStart : last.plusDays(1);
        LocalDate end = LocalDate.now().minusDays(1);

        log.info("【聚光】全量同步启动：start={} end={} last={}", start, end, last);

        int total = syncJuguangByDay(start, end);

        log.info("【聚光】全量同步结束，总新增 {}", total);
        return total;
    }

    @Override
    public int syncYesterdayJuguangRecords() {

        LocalDate day = LocalDate.now().minusDays(1);

        log.info("【聚光】昨日同步启动：{}", day);

        int total = syncJuguangByDay(day, day);

        log.info("【聚光】昨日同步结束：{} 新增 {}", day, total);
        return total;
    }


    /**
     * 聚光：按日期区间逐天同步（顺序）
     */
    private int syncJuguangByDay(LocalDate start, LocalDate end) {

        if (start.isAfter(end)) {
            log.warn("【聚光】同步区间非法，start > end，直接返回。start={} end={}", start, end);
            return 0;
        }

        long totalDays = ChronoUnit.DAYS.between(start, end) + 1;
        long index = 1;

        int totalInsert = 0;

        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {

            long leftDays = totalDays - index;

            log.info("【聚光】进度：第 {}/{} 天（剩余 {} 天），当前日期：{}",
                    index, totalDays, leftDays, day);

            int cnt = syncOneDayJuguang(day);
            totalInsert += cnt;

            log.info("【聚光】日期 {} 同步完成，当日新增 {} 条，总累计 {} 条", day, cnt, totalInsert);

            index++;
        }

        log.info("【聚光】全部日期同步完成，总新增 {} 条数据。", totalInsert);
        return totalInsert;
    }


    /**
     * 聚光：某一天的所有广告主（顺序遍历）
     * 加入双月消耗判断：只同步 biMonthConsumeStatus 中包含当前双月的账号
     */
    private int syncOneDayJuguang(LocalDate day) {

        log.info("【聚光】开始同步日期：{}", day);

        TokenEntity jgToken = tokenService.list().stream()
                .filter(t -> "xhs-token".equals(t.getTokenType()))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("未找到聚光 Token（tokenType = xhs-token）"));

        String token = jgToken.getAccessToken();

        List<UserEntity> accounts = userService.list();
        if (accounts == null || accounts.isEmpty()) {
            log.warn("【聚光】无可用子账户，日期 {} 直接返回。", day);
            return 0;
        }

        int totalInsert = 0;

        // 当天所在双月
        String biMonth = getBiMonth(day);

        for (UserEntity acc : accounts) {

            Long advertiserId = acc.getAdvertiserId();
            if (advertiserId == null) {
                log.debug("【聚光】账户 {} advertiserId 为空，跳过。", acc.getCompanyName());
                continue;
            }

            // === 新增：根据用户的双月消耗标记进行筛选 ===
            String consumeJson = acc.getBiMonthConsumeStatus();

            if (consumeJson == null || consumeJson.isEmpty()) {
                log.debug("【聚光-跳过】账户 {}({}) 无双月消耗配置，跳过双月 {}。",
                        acc.getCompanyName(), advertiserId, biMonth);
                continue;
            }

            List<String> consumedMonths = new ArrayList<>();
            try {
                consumedMonths = JSONArray.parseArray(consumeJson, String.class);
            } catch (Exception e) {
                log.warn("【聚光】账户 {}({}) biMonthConsumeStatus 解析失败：{}，原值={}",
                        acc.getCompanyName(), advertiserId, e.getMessage(), consumeJson);
            }

            if (consumedMonths == null || !consumedMonths.contains(biMonth)) {
                log.debug("【聚光-跳过】账户 {}({}) 在双月 {} 无消耗记录，跳过日期 {}。",
                        acc.getCompanyName(), advertiserId, biMonth, day);
                continue;
            }

            try {
                int cnt = syncOneJuguangAccount(acc, token, day);
                totalInsert += cnt;
            } catch (Exception e) {
                log.error("【聚光】账户 {}({}) 在日期 {} 同步失败：{}",
                        acc.getCompanyName(), advertiserId, day, e.getMessage(), e);
            }
        }

        log.info("【聚光】日期 {} 同步完成，总新增 {} 条", day, totalInsert);
        return totalInsert;
    }


    /**
     * 同步某一天的某个聚光广告主（顺序调用）
     */
    private int syncOneJuguangAccount(UserEntity acc, String token, LocalDate day) {

        Long advertiserId = acc.getAdvertiserId();
        String advertiserIdStr = String.valueOf(advertiserId);
        String dayStr = day.toString();

        log.debug("【聚光】账户 {}({}) 日期 {} 开始同步……",
                acc.getCompanyName(), advertiserIdStr, dayStr);

        JSONObject first = XhsApiUtil.fetchJuguangPage(
                token,
                advertiserIdStr,
                1,
                50,
                dayStr,
                dayStr
        );

        if (first == null || !first.getBooleanValue("success")) {
            log.debug("【聚光】账户 {}({}) 日期 {} 首次请求失败或 success=false",
                    acc.getCompanyName(), advertiserIdStr, dayStr);
            return 0;
        }

        JSONObject data = first.getJSONObject("data");
        if (data == null) {
            log.debug("【聚光】账户 {}({}) 日期 {} data=null",
                    acc.getCompanyName(), advertiserIdStr, dayStr);
            return 0;
        }

        int total = data.getIntValue("total");
        int pageSize = data.getIntValue("page_size");
        int totalPages = data.getIntValue("total_page");

        if (pageSize <= 0) pageSize = 50;
        if (totalPages <= 0) {
            totalPages = (int) Math.ceil(total * 1.0 / pageSize);
        }

        log.debug("【聚光】账户 {}({}) 日期 {} 预计处理 {} 条，{} 页",
                acc.getCompanyName(), advertiserIdStr, dayStr, total, totalPages);

        int insertCount = 0;

        insertCount += saveJuguangRecords(data.getJSONArray("history_list"), acc, dayStr);

        // 2 ~ n 页（顺序请求）
        for (int p = 2; p <= totalPages; p++) {

            JSONObject pageJson = XhsApiUtil.fetchJuguangPage(
                    token,
                    advertiserIdStr,
                    p,
                    pageSize,
                    dayStr,
                    dayStr
            );

            if (pageJson == null || !pageJson.getBooleanValue("success")) {
                log.debug("【聚光】账户 {}({}) 日期 {} 第 {} 页请求失败或 success=false",
                        acc.getCompanyName(), advertiserIdStr, dayStr, p);
                continue;
            }

            JSONObject pdata = pageJson.getJSONObject("data");
            if (pdata == null) {
                log.debug("【聚光】账户 {}({}) 日期 {} 第 {} 页 data=null",
                        acc.getCompanyName(), advertiserIdStr, dayStr, p);
                continue;
            }

            insertCount += saveJuguangRecords(pdata.getJSONArray("history_list"), acc, dayStr);

            try {
                Thread.sleep(200L);
            } catch (InterruptedException ignored) {
            }
        }

        log.debug("【聚光】账户 {}({}) 日期 {} 同步完成，新增 {} 条",
                acc.getCompanyName(), advertiserIdStr, dayStr, insertCount);

        return insertCount;
    }


    /**
     * 保存聚光记录（只在失败时打日志）
     */
    private int saveJuguangRecords(JSONArray list, UserEntity acc, String dayStr) {

        if (list == null || list.isEmpty()) return 0;

        int cnt = 0;
        int total = list.size();

        for (int i = 0; i < total; i++) {

            JSONObject r = list.getJSONObject(i);

            SelfEntity e = new SelfEntity();
            e.setPlatform("聚光");
            e.setSubAccountId(acc.getVirtualSellerId());
            e.setSubAccountName(acc.getVirtualSellerName());
            e.setAdvertiserName(acc.getCompanyName());
            e.setOperator(r.getString("opt_account_name"));
            e.setOperateTime(r.getString("opt_time"));
            e.setOperateType(r.getString("opt_type_name"));
            e.setOperateObject(r.getString("opt_object"));
            e.setIp(r.getString("opt_ip"));

            try {
                this.add(e);
                cnt++;
            } catch (Exception ex) {
                log.error("【聚光失败】账户={} 日期={} 第 {}/{} 条错误：{} (时间={})",
                        acc.getCompanyName(), dayStr, (i + 1), total,
                        ex.getMessage(), e.getOperateTime());
            }
        }
        return cnt;
    }

    /**
     * ⑥ 乘风平台 · 补齐缺失天数（独立接口）
     * 扫描每个子账户的最后同步日期 → 自动补齐至昨日
     */
    /**
     * ⑥ 乘风平台 · 补齐缺失天数（独立接口）
     * 扫描每个子账户的最后同步日期 → 自动补齐至昨日
     * 已移除：补漏限流逻辑（不再 sleep）
     */
    public int fixMissingChengfeng() {

        // ⭐ 不再启用 isFixMode，避免触发限流
        log.warn("【乘风补漏】开始扫描所有子账户的缺失日期……");

        isFixMode = true;

        List<UserEntity> accounts = userService.list();
        if (accounts == null || accounts.isEmpty()) {
            log.warn("【乘风补漏】无子账户，结束");
            return 0;
        }

        TokenEntity cfToken = tokenService.list().stream()
                .filter(t -> "xhs-access-token-chengfeng".equals(t.getTokenType()))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("未找到乘风 Token"));

        String token = cfToken.getAccessToken();
        int totalInsert = 0;

        for (UserEntity acc : accounts) {

            String vSellerId = acc.getVirtualSellerId();
            if (vSellerId == null) continue;

            // 查该子账户最后同步日期
            SelfEntity lastRecord = this.queryChain()
                    .eq(SelfEntity::getPlatform, "乘风")
                    .eq(SelfEntity::getSubAccountId, vSellerId)
                    .orderBy(SelfEntity::getOperateTime, false)
                    .limit(1)
                    .one();

            LocalDate lastAcc = null;
            if (lastRecord != null && lastRecord.getOperateTime() != null) {
                lastAcc = LocalDate.parse(lastRecord.getOperateTime().substring(0, 10));
            }

            // 计算补漏起始
            LocalDate needStart = (lastAcc == null)
                    ? SELF_ACTIVE_START_DATE
                    : lastAcc.plusDays(1);

            LocalDate needEnd = LocalDate.now().minusDays(1);

            if (needStart.isAfter(needEnd)) {
                log.info("【乘风补漏】账户 {}({}) 无需补漏", acc.getCompanyName(), vSellerId);
                continue;
            }

            log.warn("【乘风补漏】账户 {}({}) 需要补：{} 至 {}",
                    acc.getCompanyName(), vSellerId, needStart, needEnd);

            // ⭐ 按天补漏，但不再限流
            for (LocalDate day = needStart; !day.isAfter(needEnd); day = day.plusDays(1)) {
                totalInsert += syncOneChengfengAccount(acc, token, day);
            }
        }


        isFixMode = false; // ⭐ 补漏模式关闭

        log.warn("【乘风补漏】补漏完成，总新增 {} 条", totalInsert);
        return totalInsert;
    }

    /**
     * ⑦ 聚光平台 · 补齐缺失天数（独立接口）
     */
    public int fixMissingJuguang() {

        log.warn("【聚光补漏】开始扫描所有子账户的缺失日期……");

        List<UserEntity> accounts = userService.list();
        if (accounts == null || accounts.isEmpty()) {
            log.warn("【聚光补漏】无子账户，结束");
            return 0;
        }

        TokenEntity jgToken = tokenService.list().stream()
                .filter(t -> "xhs-token".equals(t.getTokenType()))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("未找到聚光 Token"));

        String token = jgToken.getAccessToken();
        int totalInsert = 0;

        for (UserEntity acc : accounts) {

            String subId = acc.getVirtualSellerId();
            if (subId == null) continue;

            // 获取该子账户最后日期
            LocalDate lastAcc = this.queryChain()
                    .eq(SelfEntity::getPlatform, "聚光")
                    .eq(SelfEntity::getSubAccountId, subId)
                    .orderBy(SelfEntity::getOperateTime, false)
                    .limit(1)
                    .one() == null ?
                    null :
                    LocalDate.parse(
                            this.queryChain()
                                    .eq(SelfEntity::getPlatform, "聚光")
                                    .eq(SelfEntity::getSubAccountId, subId)
                                    .orderBy(SelfEntity::getOperateTime, false)
                                    .limit(1)
                                    .one()
                                    .getOperateTime()
                                    .substring(0, 10)
                    );

            LocalDate needStart = (lastAcc == null)
                    ? SELF_ACTIVE_START_DATE
                    : lastAcc.plusDays(1);

            LocalDate needEnd = LocalDate.now().minusDays(1);

            if (needStart.isAfter(needEnd)) {
                log.info("【聚光补漏】账户 {}({}) 无需补漏", acc.getCompanyName(), subId);
                continue;
            }

            log.warn("【聚光补漏】账户 {}({}) 需要补：{} 至 {}",
                    acc.getCompanyName(), subId, needStart, needEnd);

            for (LocalDate day = needStart; !day.isAfter(needEnd); day = day.plusDays(1)) {
                totalInsert += syncOneJuguangAccount(acc, token, day);
            }
        }

        log.warn("【聚光补漏】补漏完成，总新增 {} 条", totalInsert);
        return totalInsert;
    }


    @Override
    public int fixMissingChengfengBySubAccount(String virtualSellerId) {

        log.warn("【乘风-单账户补漏】开始，virtualSellerId={}", virtualSellerId);

        UserEntity acc = userService.queryChain()
                .eq(UserEntity::getVirtualSellerId, virtualSellerId)
                .one();

        if (acc == null) {
            throw new RuntimeException("未找到对应子账户，virtualSellerId=" + virtualSellerId);
        }

        SelfEntity lastRecord = this.queryChain()
                .eq(SelfEntity::getPlatform, "乘风")
                .eq(SelfEntity::getSubAccountId, virtualSellerId)
                .orderBy(SelfEntity::getOperateTime, false)
                .limit(1)
                .one();

        LocalDate lastDate = null;
        if (lastRecord != null && lastRecord.getOperateTime() != null) {
            lastDate = LocalDate.parse(lastRecord.getOperateTime().substring(0, 10));
        }

        LocalDate start = (lastDate == null)
                ? SELF_ACTIVE_START_DATE
                : lastDate.plusDays(1);

        LocalDate end = LocalDate.now().minusDays(1);

        if (start.isAfter(end)) {
            log.info("【乘风-单账户补漏】无需补漏，virtualSellerId={}", virtualSellerId);
            return 0;
        }

        TokenEntity token = tokenService.list().stream()
                .filter(t -> "xhs-access-token-chengfeng".equals(t.getTokenType()))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("未找到乘风 Token"));

        int totalInsert = 0;

        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            totalInsert += syncOneChengfengAccount(acc, token.getAccessToken(), day);
        }

        log.warn("【乘风-单账户补漏】完成，新增 {} 条，virtualSellerId={}",
                totalInsert, virtualSellerId);

        return totalInsert;
    }


    @Override
    public int fixMissingJuguangByAdvertiser(Long advertiserId) {

        log.warn("【聚光-单账户补漏】开始，advertiserId={}", advertiserId);

        UserEntity acc = userService.queryChain()
                .eq(UserEntity::getAdvertiserId, advertiserId)
                .one();

        if (acc == null) {
            throw new RuntimeException("未找到对应广告主，advertiserId=" + advertiserId);
        }

        SelfEntity lastRecord = this.queryChain()
                .eq(SelfEntity::getPlatform, "聚光")
                .eq(SelfEntity::getSubAccountId, acc.getVirtualSellerId())
                .orderBy(SelfEntity::getOperateTime, false)
                .limit(1)
                .one();

        LocalDate lastDate = null;
        if (lastRecord != null && lastRecord.getOperateTime() != null) {
            lastDate = LocalDate.parse(lastRecord.getOperateTime().substring(0, 10));
        }

        LocalDate start = (lastDate == null)
                ? SELF_ACTIVE_START_DATE
                : lastDate.plusDays(1);

        LocalDate end = LocalDate.now().minusDays(1);

        if (start.isAfter(end)) {
            log.info("【聚光-单账户补漏】无需补漏，advertiserId={}", advertiserId);
            return 0;
        }

        TokenEntity token = tokenService.list().stream()
                .filter(t -> "xhs-token".equals(t.getTokenType()))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("未找到聚光 Token"));

        int totalInsert = 0;

        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            totalInsert += syncOneJuguangAccount(acc, token.getAccessToken(), day);
        }

        log.warn("【聚光-单账户补漏】完成，新增 {} 条，advertiserId={}",
                totalInsert, advertiserId);

        return totalInsert;
    }



}
