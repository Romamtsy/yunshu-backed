package com.cool.modules.x2.service.impl;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.publics.xiaohongshu.XhsApiUtil;
import com.cool.modules.general.entity.TokenEntity;
import com.cool.modules.general.service.TokenService;
import com.cool.modules.x2.entity.*;
import com.cool.modules.x2.mapper.TargetDetailMapper;
import com.cool.modules.x2.service.*;
import com.cool.modules.x2.vo.*;
import com.cool.modules.xhs.entity.PoliceEntity;
import com.cool.modules.xhs.service.PoliceService;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

import static com.cool.modules.x2.entity.table.SPUDetailEntityTableDef.SPUDETAIL_ENTITY;
import static com.cool.modules.x2.entity.table.TargetDetailEntityTableDef.TARGET_DETAIL_ENTITY;
import static com.mybatisflex.core.query.QueryMethods.column;
import static com.mybatisflex.core.query.QueryMethods.sum;

/**
 * 小红书x2-品牌公司数据
 */
@Service
public class TargetDetailServiceImpl extends BaseServiceImpl<TargetDetailMapper, TargetDetailEntity> implements TargetDetailService {

    private static final Logger log = LoggerFactory.getLogger(TargetDetailServiceImpl.class);
    private TokenService tokenService;
    private AdIndustryMatchService adIndustryMatchService;
    private SPUDetailService sPUDetailService;
    private PgyNoteDetailService pgyNoteDetailService;
    private UnbindNoteDetailService unbindNoteDetailService;
    private PoliceService policeService;

    public TargetDetailServiceImpl(TokenService tokenService,AdIndustryMatchService adIndustryMatchService,
                                   SPUDetailService sPUDetailService,PgyNoteDetailService pgyNoteDetailService,
                                   UnbindNoteDetailService unbindNoteDetailService,PoliceService policeService) {
        this.tokenService  = tokenService;
        this.adIndustryMatchService  = adIndustryMatchService;
        this.sPUDetailService  = sPUDetailService;
        this.pgyNoteDetailService  = pgyNoteDetailService;
        this.unbindNoteDetailService  = unbindNoteDetailService;
        this.policeService  = policeService;
    }


    /**
     * 小红书x2-获取品牌公司数据
     * @return T/F
     */
    @Transactional
    @Override
    public void getTargetDetailList() throws Exception {

        // 获取 cookie
        TokenEntity token = tokenService.list(
                new QueryWrapper().create().eq(TokenEntity::getTokenType, "xhs-access-token-partner")
        ).stream().findFirst().orElse(null);

        if (token == null) {
            throw new RuntimeException("❌ 未找到 xhs-access-token-partner");
        }

        String cookie = "access-token-partner.xiaohongshu.com=" + token.getAccessToken();

        int pageNo = 1;
        int pageSize = 100;
        LocalDate end = LocalDate.now().minusDays(1);
//        LocalDate end = LocalDate.of(2025, 11, 1);
//        LocalDate start = LocalDate.of(2025, 10, 31);
//        LocalDate start = end.minusDays(7);
        // 开始时间取昨日所处双月第一天
        int month = end.getMonthValue();
        int biMonthStartMonth = (month % 2 == 0) ? month - 1 : month;
        LocalDate start = LocalDate.of(end.getYear(), biMonthStartMonth, 1);

        String endDate = end.toString();
        String startDate = start.toString();

        log.info("🚀 小红书 Dashboard 数据同步开始：{} 至 {}", startDate, endDate);

        // 🔥 一次性批量装载，减少数据库交互
        List<TargetDetailEntity> totalList = new ArrayList<>();

        while (true) {

            String body = XhsApiUtil.getDashboardData(cookie, pageNo, pageSize, startDate, endDate);
            JSONObject json = JSON.parseObject(body);

            JSONObject detailListVo = json.getJSONObject("data").getJSONObject("detailListVo");
            JSONArray detailVoList = detailListVo.getJSONArray("detailVoList");
            int pageCount = detailListVo.getIntValue("pageCount");

            log.info("➡ 正在同步第 {}/{} 页，共 {} 条", pageNo, pageCount, detailVoList.size());

            for (Object obj : detailVoList) {
                totalList.add(parseTargetDetail((JSONObject) obj));
            }

            if (pageNo >= pageCount) break;

            pageNo++;
        }
        // 临时应对小红书日期bug
        totalList = totalList.stream()
                .filter(e -> {
                    LocalDate d = e.getDateKey();
                    return d != null && !d.isBefore(start) && !d.isAfter(end);
                })
                .toList();


        // 🚀 所有数据已加载完毕 → 批量写入数据库
        batchInsertOrUpdateTargetDetail(totalList,end);

        log.info("🎉 小红书 Dashboard 数据同步完成！");
    }


    private TargetDetailEntity parseTargetDetail(JSONObject item) {

        JSONArray targetList = item.getJSONArray("targetList");

        Map<String, Object> map = new HashMap<>();

        for (Object t : targetList) {
            JSONObject tObj = (JSONObject) t;
            String code = tObj.getString("targetCode");
            String value = tObj.getString("targetValue");

            if (value != null) {
                value = value.replace(",", "");
            }

            map.put(code, value);
        }

        String jsonStr = JSON.toJSONString(map);
        jsonStr = StrUtil.toCamelCase(jsonStr);

        return JSON.parseObject(jsonStr, TargetDetailEntity.class);
    }

    @Transactional
    public void batchInsertOrUpdateTargetDetail(List<TargetDetailEntity> list,LocalDate end) {

        if (list.isEmpty()) return;

        // 提取唯一键字段
        List<String> sellerIds = list.stream().map(TargetDetailEntity::getVirtualSellerId).distinct().toList();
        List<String> platforms = list.stream().map(TargetDetailEntity::getPlatform).distinct().toList();
        List<LocalDate> dates   = list.stream().map(TargetDetailEntity::getDateKey).distinct().toList();

        // ⬇️ 一次性查出所有旧数据（避免 N 次 select）
        List<TargetDetailEntity> oldList = list(
                new QueryWrapper().create()
                        .in(TargetDetailEntity::getVirtualSellerId, sellerIds)
                        .in(TargetDetailEntity::getPlatform, platforms)
                        .in(TargetDetailEntity::getDateKey, dates)
        );

        // 旧数据映射：sellerId-platform-dateKey → entity
        Map<String, TargetDetailEntity> oldMap = oldList.stream()
                .collect(Collectors.toMap(
                        e -> e.getVirtualSellerId() + "-" + e.getPlatform() + "-" + e.getDateKey(),
                        e -> e
                ));

        List<TargetDetailEntity> newList = new ArrayList<>();
        List<TargetDetailEntity> updateList = new ArrayList<>();
        // 需要更新末消日期的子账户
        Set<String> needUpdateLastUseSellerIds = new HashSet<>();

        // 更新所属行业
        // 一次查出行业匹配表（避免循环查数据库）
        List<AdIndustryMatchEntity> matchList = adIndustryMatchService.list();

        // 转成 Map → key = 一级行业 + "#" + 二级行业
        Map<String, String> matchMap = matchList.stream()
                .collect(Collectors.toMap(
                        e -> e.getFirstAdIndustryName() + "#" + e.getSecondAdIndustryName(),
                        AdIndustryMatchEntity::getIndustry
                ));

        for (TargetDetailEntity e : list) {
            String key = e.getVirtualSellerId() + "-" + e.getPlatform() + "-" + e.getDateKey();

            // 当消耗大于0,且日期是昨天时更新末消字段
            // 当消耗大于0,且日期是昨天时 → 标记末消
            if (
                    e.getDateKey().equals(end)
                            && e.getJjCashAmount() != null
                            && e.getJjCashAmount().compareTo(BigDecimal.ZERO) > 0
                            && e.getVirtualSellerId() != null
            ) {
                needUpdateLastUseSellerIds.add(e.getVirtualSellerId());
            }


            String keyIndustry = (e.getFirstAdIndustryName() == null ? "" : e.getFirstAdIndustryName())
                    + "#" +
                    (e.getSecondAdIndustryName() == null ? "" : e.getSecondAdIndustryName());

            // 如果匹配到了行业 → 设置
            if (matchMap.containsKey(keyIndustry)) {
                e.setIndustry(matchMap.get(keyIndustry));
            } else {
                e.setIndustry("未分类"); // 可选默认值
            }

            if (oldMap.containsKey(key)) {
                e.setId(oldMap.get(key).getId());
                updateList.add(e);
            } else {
                newList.add(e);
            }
        }

        // ==============================
        // 批量更新 Policy 末消日期
        // ==============================
        if (!needUpdateLastUseSellerIds.isEmpty()) {

            List<PoliceEntity> policyList = policeService.list(
                    QueryWrapper.create()
                            .in(PoliceEntity::getSubAccountId, needUpdateLastUseSellerIds)
            );

            if (!policyList.isEmpty()) {

                List<PoliceEntity> policyUpdateList = new ArrayList<>();

                for (PoliceEntity p : policyList) {

                    // 只更新比当前更晚的末消日期，避免回退
                    if (
                            p.getLastUseDate() == null
                                    || end.toString().compareTo(p.getLastUseDate()) > 0
                    ) {
                        p.setLastUseDate(end.toString());
                        policyUpdateList.add(p);
                    }
                }

                if (!policyUpdateList.isEmpty()) {
                    policeService.updateBatch(policyUpdateList);
                    log.info("🔄 更新 Policy 末消日期 {} 条", policyUpdateList.size());
                }
            }
        }


        // 批量新增
        if (!newList.isEmpty()) {
            saveBatch(newList);
            log.info("新增 {} 条", newList.size());
        }

        // 批量更新
        if (!updateList.isEmpty()) {
            updateBatch(updateList);
            log.info("更新 {} 条", updateList.size());
        }
    }


    /**
     * 小红书x2-计算X2基础推算数据
     */
    @Transactional
    @Override
    public void countX2Base() throws Exception {

        log.info("🚀 开始执行：小红书 X2 全量统计任务...");

        // 昨日双月
        LocalDate yesterday = LocalDate.now().minusDays(1);
        String targetTwoMonth = calcTwoMonth(yesterday);

        // 1.统计基础数据源（客户/主体消耗统计）
        countTargetDetail(targetTwoMonth);

        // 2.统计 蒲公英笔记合作数据
        countPgyData(targetTwoMonth);

        // 3.统计 SPU 双月数据
        countSpuData(targetTwoMonth);

        // 4.统计 解绑笔记 双月数据
        countNoteData(targetTwoMonth);

        log.info("🎉 小红书 X2 统计任务全部完成！");
    }

    @Transactional
    public void countTargetDetail(String targetTwoMonth) {

        // 1) 读取表全部数据
        List<TargetDetailEntity> list = list();
        if (list.isEmpty()) return;

        // 2) 遍历全部记录，计算双月 twoMonth 字段
        for (TargetDetailEntity e : list) {
            e.setTwoMonth(calcTwoMonth(e.getDateKey()));
        }

        list = list.stream()
                .filter(e -> targetTwoMonth.equals(e.getTwoMonth()))
                .toList();

        if (list.isEmpty()) {
            log.warn("⚠ TargetDetail 在双月 {} 中无数据，无需统计。", targetTwoMonth);
            return;
        }

        // 3) 计算：客户主体 + 双月 → 总消耗
        // key = brandCompanyName + "_" + twoMonth
        Map<String, BigDecimal> companyCostMap = new HashMap<>();

        for (TargetDetailEntity e : list) {

            BigDecimal dailyCost = safe(e.getJjCashAmount());

            String key = e.getBrandCompanyName() + "_" + e.getTwoMonth();

            companyCostMap.merge(key, dailyCost, BigDecimal::add);
        }

        // 4) 将计算出的 companyCostAll & isEffectiveCompany 回写到每条记录中
        for (TargetDetailEntity e : list) {

            String key = e.getBrandCompanyName() + "_" + e.getTwoMonth();
            BigDecimal total = companyCostMap.getOrDefault(key, BigDecimal.ZERO);

            e.setCompanyCostAll(total);

            // 是否有效客户：>=180000 则有效
            e.setIsEffectiveCompany(total.compareTo(new BigDecimal("180000")) >= 0 ? 1 : 0);
        }

        // 5) 统一保存
        updateBatch(list);

        log.info("✔ TargetDetail 单表统计完成，共更新 {}", list.size());
    }

    @Transactional
    public void countPgyData(String targetTwoMonth) {

        // 1) 查询全部数据
        List<PgyNoteDetailEntity> list = pgyNoteDetailService.list();
        if (list.isEmpty()) return;

        // 2) 先计算 twoMonth、oneNoteCost
        for (PgyNoteDetailEntity e : list) {

            // 2.1 所属双月（按 notePublishTime 来）
            LocalDate date = null;
            try {
                date = LocalDate.parse(e.getNotePublishTime().substring(0, 10));
            } catch (Exception ex) {
                // 避免意外格式导致报错
                continue;
            }
            e.setTwoMonth(calcTwoMonth(date));

            // 2.2 单笔记消耗 = kol_price + total_platform_price
            BigDecimal kol = safe(e.getKolPrice());
            BigDecimal platform = safe(e.getTotalPlatformPrice());
            e.setOneNoteCost(kol.add(platform));
        }

        list = list.stream()
                .filter(e -> targetTwoMonth.equals(e.getTwoMonth()))
                .toList();

        if (list.isEmpty()) {
            log.warn("⚠ pgy 在双月 {} 中无数据，无需统计。", targetTwoMonth);
            return;
        }

        // 3) 统计：single SPU cost（按 SPU + 双月聚合 oneNoteCost）
        // key = spuName + "_" + twoMonth
        Map<String, BigDecimal> spuCostMap = new HashMap<>();

        for (PgyNoteDetailEntity e : list) {
            String key = e.getSpuName() + "_" + e.getTwoMonth();
            spuCostMap.merge(key, safe(e.getOneNoteCost()), BigDecimal::add);
        }

        // 4) 回写 oneSpuCost
        for (PgyNoteDetailEntity e : list) {
            String key = e.getSpuName() + "_" + e.getTwoMonth();
            e.setOneSpuCost(spuCostMap.getOrDefault(key, BigDecimal.ZERO));
        }

        // 5) 批量更新
        pgyNoteDetailService.updateBatch(list);

        log.info("✔ PgyNoteDetail 统计完成，共更新 {} 条", list.size());
    }

    @Transactional
    public void countSpuData(String targetTwoMonth) {

        // 1) 查询所有 SPU 记录
        List<SPUDetailEntity> list = sPUDetailService.list();
        if (list.isEmpty()) return;

        // 2) 计算双月字段 twoMonth
        for (SPUDetailEntity e : list) {
            e.setTwoMonth(calcTwoMonth(e.getDateKey()));
        }

        list = list.stream()
                .filter(e -> targetTwoMonth.equals(e.getTwoMonth()))
                .toList();

        if (list.isEmpty()) {
            log.warn("⚠ spu 在双月 {} 中无数据，无需统计。", targetTwoMonth);
            return;
        }

        // ----------------------------
        // 3) 预加载蒲公英表的统计（按 SPU + 双月）
        // ----------------------------
        List<PgyNoteDetailEntity> pgyList = pgyNoteDetailService.list();

        Map<String, BigDecimal> pgySumMap = new HashMap<>();

        for (PgyNoteDetailEntity p : pgyList) {

            LocalDate publishDate = LocalDate.parse(p.getNotePublishTime().substring(0, 10));
            String twoMonth = calcTwoMonth(publishDate);

            String key = p.getSpuName() + "_" + twoMonth;

            BigDecimal cost = safe(p.getKolPrice()).add(safe(p.getTotalPlatformPrice()));

            pgySumMap.merge(key, cost, BigDecimal::add);
        }

        // ---------------------------------------------
        // 4) 从 TargetDetail 取最新行业类别（按 virtual_seller_id）
        // ---------------------------------------------
        List<TargetDetailEntity> targetList = list();
        Map<String, String> industryMap = new HashMap<>();

        targetList.stream()
                .sorted((a,b)->b.getDateKey().compareTo(a.getDateKey()))
                .forEach(t -> {
                    industryMap.putIfAbsent(t.getVirtualSellerId(), t.getIndustry());
                });

        // ----------------------------
        // 5) 统计 SPU 双月消耗（按 SPU + 双月）
        // ----------------------------
        Map<String, BigDecimal> rtbMap = new HashMap<>();
        Map<String, BigDecimal> seedingMap = new HashMap<>();
        Map<String, BigDecimal> closedArkMap = new HashMap<>();
        Map<String, BigDecimal> clueMap = new HashMap<>();

        for (SPUDetailEntity e : list) {
            String key = e.getSpuName() + "_" + e.getTwoMonth();

            rtbMap.merge(key, safe(e.getRtbCashCost()), BigDecimal::add);
            seedingMap.merge(key, safe(e.getSeedingCashCost()), BigDecimal::add);
            closedArkMap.merge(key, safe(e.getClosedArkCashCost()), BigDecimal::add);
            clueMap.merge(key, safe(e.getClueCashCost()), BigDecimal::add);
        }

        // ----------------------------
        // 6) 回写统计结果
        // ----------------------------
        for (SPUDetailEntity e : list) {

            String key = e.getSpuName() + "_" + e.getTwoMonth();

            // 蒲公英
            BigDecimal pgyCost = pgySumMap.getOrDefault(key, BigDecimal.ZERO);
            e.setSpuPgyCostAll(pgyCost);

            // 双月竞价累加
            BigDecimal rtb = rtbMap.getOrDefault(key, BigDecimal.ZERO);
            BigDecimal seeding = seedingMap.getOrDefault(key, BigDecimal.ZERO);
            BigDecimal closedArk = closedArkMap.getOrDefault(key, BigDecimal.ZERO);
            BigDecimal clue = clueMap.getOrDefault(key, BigDecimal.ZERO);

            e.setRtbCashCostAll(rtb);
            e.setSeedingCashCostAll(seeding);
            e.setClosedArkCashCostAll(closedArk);
            e.setClueCashCostAll(clue);

            // 是否满足双投 SPU：双月总消耗≥20000 且 pgy≥500
            BigDecimal monthTotal = rtb;
            e.setIsDoubleMeetSpu(
                    monthTotal.compareTo(new BigDecimal("20000")) >= 0 &&
                            pgyCost.compareTo(new BigDecimal("500")) >= 0 ? 1 : 0
            );

            // 是否满足种销双投
            boolean ok = seeding.compareTo(new BigDecimal("1000")) >= 0
                    && closedArk.compareTo(new BigDecimal("1000")) >= 0
                    && seeding.add(closedArk).compareTo(new BigDecimal("10000")) >= 0;

            e.setIsPlantingSell(ok ? 1 : 0);

            // 行业
            e.setIndustry(industryMap.getOrDefault(e.getVirtualSellerId(), "未分类"));
        }

        // 7) 批量更新
        sPUDetailService.updateBatch(list);

        log.info("✔ SPUDetail 统计完成：{}条", list.size());
    }

    @Transactional
    public void countNoteData(String targetTwoMonth) {

        // 1) 查询全部解绑笔记数据
        List<UnbindNoteDetailEntity> list = unbindNoteDetailService.list();
        if (list.isEmpty()) {
            log.warn("⚠ unbind_note_detail 表无数据");
            return;
        }

        // 2) 计算 twoMonth 字段
        for (UnbindNoteDetailEntity e : list) {

            LocalDate date = e.getDateKey();
            if (date == null) {
                // 如果 date_key 异常，跳过
                continue;
            }

            e.setTwoMonth(calcTwoMonth(date));
        }

        // 仅处理目标双月
        list = list.stream()
                .filter(e -> targetTwoMonth.equals(e.getTwoMonth()))
                .toList();

        if (list.isEmpty()) {
            log.warn("⚠ UnbindNote 在双月 {} 中无数据，无需统计。", targetTwoMonth);
            return;
        }

        // 3) 聚合笔记消耗：noteId + doubleMonth 作为 key
        // key = noteId + "_" + twoMonth
        Map<String, BigDecimal> noteCostMap = new HashMap<>();

        for (UnbindNoteDetailEntity e : list) {

            String key = e.getNoteId() + "_" + e.getTwoMonth();

            BigDecimal cost = safe(e.getCost());

            noteCostMap.merge(key, cost, BigDecimal::add);
        }

        // 4) 回写 noteCostAll
        for (UnbindNoteDetailEntity e : list) {

            String key = e.getNoteId() + "_" + e.getTwoMonth();

            BigDecimal totalCost = noteCostMap.getOrDefault(key, BigDecimal.ZERO);

            e.setNoteCostAll(totalCost);
        }

        // 5) 批量更新
        unbindNoteDetailService.updateBatch(list);

        log.info("✔ UnbindNoteDetail 统计完成：{} 条", list.size());
    }


    /**
     * 双月计算
     * 例：7月 → 7-8月，10月 → 9-10月
     */
    private String calcTwoMonth(LocalDate date) {
        int month = date.getMonthValue();
        int start = (month % 2 == 1) ? month : month - 1;
        int end = start + 1;
        return date.getYear() + "年" + start + "月-" + end + "月";
    }

    /** null 安全处理 */
    private BigDecimal safe(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }


    /**
     * 小红书x2-有效客户数监测多维表
     * @return List<AccountMonitorEntity></>
     */
    @Override
    public Page<TargetEffectiveCompanyPageVo> TargetEffectiveCompanyPage(cn.hutool.json.JSONObject params, Page<TargetEffectiveCompanyPageVo> page) {
        QueryWrapper qw = new QueryWrapper()
                .select(
                        TARGET_DETAIL_ENTITY.BRAND_COMPANY_NAME.as("brandCompanyName"),
                        TARGET_DETAIL_ENTITY.COMPANY_COST_ALL.as("companyCostAll"),
                        TARGET_DETAIL_ENTITY.IS_EFFECTIVE_COMPANY.as("isEffectiveCompany"),
                        TARGET_DETAIL_ENTITY.INDUSTRY.as("industry"),
                        TARGET_DETAIL_ENTITY.TWO_MONTH.as("doubleMonth")
                        )
                .from(TARGET_DETAIL_ENTITY)
                .groupBy(
                        TARGET_DETAIL_ENTITY.BRAND_COMPANY_NAME,
                        TARGET_DETAIL_ENTITY.COMPANY_COST_ALL,
                        TARGET_DETAIL_ENTITY.IS_EFFECTIVE_COMPANY,
                        TARGET_DETAIL_ENTITY.INDUSTRY,
                        TARGET_DETAIL_ENTITY.TWO_MONTH
                );

        // ========= where 条件 =========
        if (params != null) {
            if (params.containsKey("spuName")) {
                qw.and(TARGET_DETAIL_ENTITY.BRAND_COMPANY_NAME.like(params.getStr("spuName")));
            }
            if (params.containsKey("companyCostAll")) {
                qw.and(TARGET_DETAIL_ENTITY.COMPANY_COST_ALL.like(params.getStr("companyCostAll")));
            }
            if (params.containsKey("isEffectiveCompany")) {
                qw.and(TARGET_DETAIL_ENTITY.IS_EFFECTIVE_COMPANY.like(params.getStr("isEffectiveCompany")));
            }
            if (params.containsKey("doubleMonth")) {
                qw.and(TARGET_DETAIL_ENTITY.TWO_MONTH.like(params.getStr("doubleMonth")));
            }
        }

        // 执行分页
        return mapper.paginateAs(page, qw, TargetEffectiveCompanyPageVo.class);

    }

    @Override
    public Page<TargetJjAmountPageVo> TargetJjAmountPage(cn.hutool.json.JSONObject params, Page<TargetJjAmountPageVo> page) {


        QueryWrapper qw = new QueryWrapper()
                .select(
                        TARGET_DETAIL_ENTITY.BRAND_COMPANY_NAME.as("brandCompanyName"),
                        TARGET_DETAIL_ENTITY.INDUSTRY.as("industry"),
                        TARGET_DETAIL_ENTITY.DATE_KEY.as("dateKey"),
                        TARGET_DETAIL_ENTITY.TWO_MONTH.as("doubleMonth"),

                        // SUM(jj_cash_amount)
                        sum(TARGET_DETAIL_ENTITY.JJ_CASH_AMOUNT).as("totalJjAmount"),
                        // CASE WHEN SUM(jj_cash_amount) > 3000 THEN 1 ELSE 0 END
                        column("CASE WHEN SUM(jj_cash_amount) > 3000 THEN 1 ELSE 0 END").as("isValidAmount")
                )
                .from(TARGET_DETAIL_ENTITY)
                .groupBy(
                        TARGET_DETAIL_ENTITY.BRAND_COMPANY_NAME,
                        TARGET_DETAIL_ENTITY.INDUSTRY,
                        TARGET_DETAIL_ENTITY.DATE_KEY,
                        TARGET_DETAIL_ENTITY.TWO_MONTH
                );

        /** ========= 动态 where 条件 ========= */
        if (params != null) {
            if (params.containsKey("brandCompanyName")) {
                qw.and(TARGET_DETAIL_ENTITY.BRAND_COMPANY_NAME.like(params.getStr("brandCompanyName")));
            }
            if (params.containsKey("industry")) {
                qw.and(TARGET_DETAIL_ENTITY.INDUSTRY.eq(params.getStr("industry")));
            }
            if (params.containsKey("dateKey")) {
                qw.and(TARGET_DETAIL_ENTITY.DATE_KEY.like(params.getStr("dateKey")));
            }
            if (params.containsKey("doubleMonth")) {
                qw.and(TARGET_DETAIL_ENTITY.TWO_MONTH.eq(params.getStr("doubleMonth")));
            }
            if (params.containsKey("isValidAmount")) {
                qw.having(column("CASE WHEN SUM(jj_cash_amount) > 3000 THEN 1 ELSE 0 END").eq(params.getStr("isValidAmount")));
            }
        }

        // 分页查询
        return mapper.paginateAs(page, qw, TargetJjAmountPageVo.class);
    }

    @Override
    public Page<EffectiveRetentionVo> retentionPage(cn.hutool.json.JSONObject params,
                                                              Page<EffectiveRetentionVo> page) {

        // 查询原始数据
        List<EffectiveRetentionVo> list = mapper.queryRetention();

        // ====== 搜索条件 ======
        String name = params.getStr("brandCompanyName");
        String industry = params.getStr("industry");
        String retained = params.getStr("isRetained");
        String doubleMonth = params.getStr("doubleMonth");
        String juGuangCost = params.getStr("juGuangCost");

        List<EffectiveRetentionVo> filtered = list.stream()
                .filter(i ->
                        !"消费品".equals(i.getIndustry())      // 非消费品不过滤
                                || (
                                i.getLastJuGuangAmount() != null
                                        && i.getLastJuGuangAmount().compareTo(BigDecimal.ZERO) > 0
                        )
                )
                .filter(i -> name == null || i.getBrandCompanyName().contains(name))
                .filter(i -> industry == null || i.getIndustry().contains(industry))
                .filter(i -> retained == null || i.getIsRetained().equals(retained))
                .filter(i -> doubleMonth == null || i.getCurrentTwoMonth().equals(doubleMonth))
                .filter(i ->
                        // juGuangCost = "全部" 或 null → 不加条件
                        juGuangCost == null
                                || "全部".equals(juGuangCost)
                                // juGuangCost = "聚光" → 必须 > 0
                                || ("聚光".equals(juGuangCost)
                                && i.getLastJuGuangAmount() != null
                                && i.getLastJuGuangAmount().compareTo(BigDecimal.ZERO) > 0)
                )
                .collect(Collectors.toList());

        // ====== 手动分页 ======
        page.setTotalRow(filtered.size());

        // 计算分页区间
        long start = page.offset();
        long end = Math.min(start + page.getPageSize(), filtered.size());

        if (start < filtered.size()) {
            page.setRecords(filtered.subList((int) start, (int) end));
        } else {
            page.setRecords(Collections.emptyList());
        }

        return page;
    }

    @Override
    public Page<TargetLiveCostPageVo> liveCostPage(
            cn.hutool.json.JSONObject params,
            Page<TargetLiveCostPageVo> page) {

        QueryWrapper qw = new QueryWrapper()
                .select(
                        TARGET_DETAIL_ENTITY.VIRTUAL_SELLER_NAME.as("virtualSellerName"),
                        TARGET_DETAIL_ENTITY.VIRTUAL_SELLER_ID.as("virtualSellerId"),
                        TARGET_DETAIL_ENTITY.PLATFORM.as("platform"),

                        // SUM(jj_cash_amount)
                        sum(TARGET_DETAIL_ENTITY.JJ_CASH_AMOUNT).as("totalJjCashAmount"),

                        TARGET_DETAIL_ENTITY.TWO_MONTH.as("doubleMonth"),
                        TARGET_DETAIL_ENTITY.BRAND_COMPANY_NAME.as("brandCompanyName"),
                        TARGET_DETAIL_ENTITY.INDUSTRY.as("industry"),

                        // SUM(jj_zbtg_rctg_cash_income_amt)
                        sum(TARGET_DETAIL_ENTITY.JJ_ZBTG_RCTG_CASH_INCOME_AMT).as("totalRctgCashIncome"),

                        // SUM(jj_zbtg_zbyg_cash_income_amt)
                        sum(TARGET_DETAIL_ENTITY.JJ_ZBTG_ZBYG_CASH_INCOME_AMT).as("totalZbygCashIncome"),

                        // SUM(jj_zbtg_rctg + jj_zbtg_zbyg)
                        sum(column("jj_zbtg_rctg_cash_income_amt + jj_zbtg_zbyg_cash_income_amt")).as("totalAllIncome")
                )
                .from(TARGET_DETAIL_ENTITY)
                .where(TARGET_DETAIL_ENTITY.PLATFORM.eq("乘风"))
                .and(TARGET_DETAIL_ENTITY.INDUSTRY.eq("消费品"))
                .groupBy(
                        TARGET_DETAIL_ENTITY.VIRTUAL_SELLER_NAME,
                        TARGET_DETAIL_ENTITY.VIRTUAL_SELLER_ID,
                        TARGET_DETAIL_ENTITY.PLATFORM,
                        TARGET_DETAIL_ENTITY.TWO_MONTH,
                        TARGET_DETAIL_ENTITY.BRAND_COMPANY_NAME,
                        TARGET_DETAIL_ENTITY.INDUSTRY
                );

        /** ========= 动态检索 ========= */
        if (params != null) {

            if (params.containsKey("doubleMonth")) {
                qw.and(TARGET_DETAIL_ENTITY.TWO_MONTH.eq(params.getStr("doubleMonth")));
            }
            if (params.containsKey("virtualSellerName")) {
                qw.and(TARGET_DETAIL_ENTITY.VIRTUAL_SELLER_NAME.like(params.getStr("virtualSellerName")));
            }
            if (params.containsKey("brandCompanyName")) {
                qw.and(TARGET_DETAIL_ENTITY.BRAND_COMPANY_NAME.like(params.getStr("brandCompanyName")));
            }
        }

        return mapper.paginateAs(page, qw, TargetLiveCostPageVo.class);
    }

    /**
     * ==========================================
     * 重算并更新 Policy 表所有账户的末消日期
     * 放在 TargetDetailServiceImpl，避免依赖冲突
     * ==========================================
     */
    @Transactional
    public void syncPolicyLastUseDate() {

        log.info("🚀 开始全量同步 Policy 末消日期（TargetDetailServiceImpl）");

        // 1️⃣ 查询 TargetDetail：每个子账户最近一次有消耗的日期
        List<TargetDetailEntity> list = this.list(
                QueryWrapper.create()
                        .select(
                                TargetDetailEntity::getVirtualSellerId,
                                TargetDetailEntity::getDateKey
                        )
                        .isNotNull(TargetDetailEntity::getVirtualSellerId)
                        .gt(TargetDetailEntity::getJjCashAmount, BigDecimal.ZERO)
                        .orderBy(TargetDetailEntity::getDateKey, false)
        );

        if (list.isEmpty()) {
            log.warn("⚠ 未找到任何有消耗的 TargetDetail 数据");
            return;
        }

        // 2️⃣ virtualSellerId → 最近一次消耗日期（取最大）
        Map<String, LocalDate> lastUseMap = new HashMap<>();

        for (TargetDetailEntity e : list) {
            lastUseMap.putIfAbsent(
                    e.getVirtualSellerId(),
                    e.getDateKey()
            );
        }

        if (lastUseMap.isEmpty()) {
            log.warn("⚠ lastUseMap 为空，终止同步");
            return;
        }

        // 3️⃣ 查询 Policy（一对多）
        List<PoliceEntity> policyList = policeService.list(
                QueryWrapper.create()
                        .in(PoliceEntity::getSubAccountId, lastUseMap.keySet())
        );

        if (policyList.isEmpty()) {
            log.warn("⚠ Policy 表未命中任何子账户");
            return;
        }

        List<PoliceEntity> updateList = new ArrayList<>();

        for (PoliceEntity p : policyList) {

            LocalDate lastUseDate = lastUseMap.get(p.getSubAccountId());
            if (lastUseDate == null) continue;

            String newDate = lastUseDate.toString();

            // 不允许回退末消日期
            if (
                    p.getLastUseDate() == null
                            || newDate.compareTo(p.getLastUseDate()) > 0
            ) {
                p.setLastUseDate(newDate);
                updateList.add(p);
            }
        }

        if (!updateList.isEmpty()) {
            policeService.updateBatch(updateList);
            log.info("✅ Policy 末消日期更新 {} 条", updateList.size());
        } else {
            log.info("ℹ️ Policy 末消日期已是最新，无需更新");
        }

        log.info("🎉 Policy 末消日期同步完成（TargetDetailServiceImpl）");
    }



}