package com.cool.modules.xhs.service.impl;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.x2.entity.TargetDetailEntity;
import com.cool.modules.x2.service.TargetDetailService;
import com.cool.modules.xhs.entity.ManagementEntity;
import com.cool.modules.xhs.entity.NowDoubleSelfEntity;
import com.cool.modules.xhs.entity.SelfEntity;
import com.cool.modules.xhs.entity.TwoNameEntity;
import com.cool.modules.xhs.mapper.NowDoubleSelfMapper;
import com.cool.modules.xhs.service.ManagementService;
import com.cool.modules.xhs.service.NowDoubleSelfService;
import com.cool.modules.xhs.service.SelfService;
import com.cool.modules.xhs.service.TwoNameService;
import com.mybatisflex.core.query.QueryWrapper;
import jakarta.annotation.Resource;
import lombok.Data;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.math.RoundingMode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * 小红书-双月自运营率表 业务实现
 *
 * 核心功能：从 4 张明细表中聚合出「双月 + 平台 + 子账户」维度的自运营统计数据，并全量写入 xhs_Double_Self。
 *
 * 来源表：
 *  - xhs_Bimonthly_Postpartum（SelfEntity）        ：子账户操作明细基表
 *  - xhs_User_Management（ManagementEntity）       ：用户管理（实名状态 + weekStatusJson）
 *  - xhs_target_detail（TargetDetailEntity）       ：消耗明细（dateKey + virtualSellerId + platform + jjCashAmount）
 *  - xhs_User_Two（TwoNameEntity）                 ：主体名称 → 二代名称映射
 */
@Service
public class NowDoubleSelfServiceImpl extends BaseServiceImpl<NowDoubleSelfMapper, NowDoubleSelfEntity> implements NowDoubleSelfService {

    // ====== 注入其它业务 Service，全部走你项目的 Service 体系，不用 Db ======

    /** 子账户操作记录表（基表） */
    @Resource
    private SelfService selfService;

    /** 用户管理表（实名 + 周状态） */
    @Resource
    private ManagementService managementService;

    /** 小红书代理商消耗数据表 */
    @Resource
    private TargetDetailService targetDetailService;

    /** 二代名称表 */
    @Resource
    private TwoNameService twoNameService;

    /** operate_time 的时间格式，例如：2025-09-01 23:59:28 */
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** weekStatusJson 的业务周起点：2026-01-01 为第 1 周的开始（自然日短周） */
    private static final LocalDate WEEK_BASE_DATE = LocalDate.of(2026, 1, 1);

    // ========================================================================
    //  对外主入口：全量同步
    // ========================================================================

    /**
     * 全量同步双月自运营率数据：
     *
     * 步骤：
     *  1）从 4 张表查出所有数据
     *  2）按 platform 拆成多个“平台数据源”（乘风 / 聚光...）
     *  3）在每个平台内，按 subAccountId + belongMonth 聚合
     *  4）计算：
     *      - totalOperateCount / selfOperateCount / selfOperateRate
     *      - consume / consumeRate（同平台+同双月内占比）
     *      - tag（自运营 / 非自运营）
     *      - secondLevelName（二代名称）
     *  5）清空 xhs_Double_Self
     *  6）批量写入聚合结果
     */
    @Override
    public void syncAll() {

        System.out.println("\n==============================");
        System.out.println("🚀【双月自运营率】全量统计开始...");
        System.out.println("==============================");

        long startTime = System.currentTimeMillis();

        // 1. 查询基表：子账户操作记录
        System.out.println("📌 STEP 1/4：加载操作记录(SelfEntity)...");
        List<SelfEntity> selfList = selfService.queryChain().list();
        System.out.println("👉 操作记录数量：" + (selfList == null ? 0 : selfList.size()));

        // 2. 用户管理表
        System.out.println("\n📌 STEP 2/4：加载用户管理(ManagementEntity)...");
        List<ManagementEntity> managementList = managementService.queryChain().list();
        System.out.println("👉 用户管理数量：" + (managementList == null ? 0 : managementList.size()));

        // 3. 消耗表
        System.out.println("\n📌 STEP 3/4：加载消耗详情(TargetDetailEntity)...");
        List<TargetDetailEntity> targetDetailList = targetDetailService.queryChain().list();
        System.out.println("👉 消耗明细数量：" + (targetDetailList == null ? 0 : targetDetailList.size()));

        // 4. 二代名称表
        System.out.println("\n📌 STEP 4/4：加载二代名称(TwoNameEntity)...");
        List<TwoNameEntity> twoNameList = twoNameService.queryChain().list();
        System.out.println("👉 二代名称数量：" + (twoNameList == null ? 0 : twoNameList.size()));

        System.out.println("\n==============================");
        System.out.println("🔥 数据加载完毕，开始按平台拆分并聚合统计...");
        System.out.println("==============================");

        // 5. 聚合统计（内部已按平台拆分）
        List<NowDoubleSelfEntity> stats = buildDoubleSelfStat(
                selfList,
                managementList,
                targetDetailList,
                twoNameList
        );

        System.out.println("\n📊 聚合完成，共生成双月统计记录：" + stats.size());

        // 6. 清空目标表（使用永真 where，避免 MyBatis-Flex 的空 where 限制）
        System.out.println("\n🧹 STEP：清空 xhs_Double_Self ...");
        QueryWrapper qw = QueryWrapper.create();
        qw.where("1 = 1");  // 防止空 where，显式声明全表删除
        this.remove(qw);
        System.out.println("🧾 表已清空！");

        // 7. 批量写入结果
        System.out.println("\n💾 STEP：写入统计结果...");
        if (!stats.isEmpty()) {
            this.saveBatch(stats);
            System.out.println("✅ 写入成功，写入条数：" + stats.size());
        } else {
            System.out.println("⚠ 未写入任何数据（统计结果为空）");
        }

        long cost = System.currentTimeMillis() - startTime;

        System.out.println("\n==============================");
        System.out.println("🎉【双月自运营率】全量计算完成！");
        System.out.println("耗时：" + cost + " ms");
        System.out.println("==============================\n");
    }

    @Override
    public List<String> belongMonthList() {
        QueryWrapper qw = QueryWrapper.create()
                .select("belong_month")
                .from("xhs_Double_Self")
                .where("belong_month IS NOT NULL AND belong_month <> ''")
                .groupBy("belong_month")
                .orderBy("belong_month", false);

        return mapper.selectListByQueryAs(qw, String.class);
    }


    // ========================================================================
    //  聚合核心：从四张表的明细数据构建 List<NowDoubleSelfEntity>
    // ========================================================================

    /**
     * 聚合核心实现（已按 platform 拆分为多个“平台数据源”）：
     *
     * 1）先构建用户管理 map & 二代名称 map
     * 2）将 SelfEntity / TargetDetailEntity 分别按 platform 拆成多组
     * 3）对每个平台单独做“子账户 + 双月”的聚合
     */
    private List<NowDoubleSelfEntity> buildDoubleSelfStat(
            List<SelfEntity> selfList,
            List<ManagementEntity> managementList,
            List<TargetDetailEntity> targetDetailList,
            List<TwoNameEntity> twoNameList
    ) {

        // ---------- 1. 用户管理：username -> ManagementEntity ----------
        Map<String, ManagementEntity> userMap = new HashMap<>();
        if (managementList != null) {
            for (ManagementEntity m : managementList) {
                if (m.getUsername() != null && !m.getUsername().isBlank()) {
                    userMap.put(m.getUsername().trim(), m);
                }
            }
        }
        System.out.println("🔎 用户管理映射构建完成，username 数量：" + userMap.size());

        // ---------- 2. 二代表：userName(主体名称) -> twoName(二代名称) ----------
        // ---------- 2. 二代表：userName(主体名称) -> twoName(二代名称) ----------
        Map<String, String> secondLevelMap = new HashMap<>();
        if (twoNameList != null) {
            for (TwoNameEntity t : twoNameList) {

                // 括号统一化（中文（） → 英文()）
                String user = normalizeName(t.getUserName());
                String two = normalizeName(t.getTwoName());

                if (user != null && two != null) {
                    secondLevelMap.put(user, two);
                }
            }
        }
        System.out.println("🔎 二代名称映射构建完成，主体名称数量：" + secondLevelMap.size());


        // ---------- 3. 将 SelfEntity 按 platform 拆分 ----------
        Map<String, List<SelfEntity>> selfByPlatform = new LinkedHashMap<>();
        if (selfList != null) {
            for (SelfEntity rec : selfList) {
                String platform = safeTrim(rec.getPlatform());
                if (platform == null) {
                    // 没平台的记录没法算消耗，直接跳过，并打个轻量日志（只输出一次）
                    continue;
                }
                selfByPlatform.computeIfAbsent(platform, k -> new ArrayList<>()).add(rec);
            }
        }
        System.out.println("📚 操作记录按平台拆分完成，平台数量：" + selfByPlatform.size());

        // ---------- 4. 将 TargetDetailEntity 也按 platform 拆分 ----------
        Map<String, List<TargetDetailEntity>> targetByPlatform = new LinkedHashMap<>();
        if (targetDetailList != null) {
            for (TargetDetailEntity t : targetDetailList) {
                String platform = safeTrim(t.getPlatform());
                if (platform == null) {
                    continue;
                }
                targetByPlatform.computeIfAbsent(platform, k -> new ArrayList<>()).add(t);
            }
        }
        System.out.println("📚 消耗记录按平台拆分完成，平台数量：" + targetByPlatform.size());

        // ---------- 5. 对每个平台单独聚合 ----------
        List<NowDoubleSelfEntity> result = new ArrayList<>();

        for (Map.Entry<String, List<SelfEntity>> platformEntry : selfByPlatform.entrySet()) {
            String platform = platformEntry.getKey();
            List<SelfEntity> platformSelfList = platformEntry.getValue();
            List<TargetDetailEntity> platformTargetList =
                    targetByPlatform.getOrDefault(platform, Collections.emptyList());

            System.out.println("\n---------------- 平台[" + platform + "] 开始聚合 ----------------");
            System.out.println("👉 该平台操作记录数：" + platformSelfList.size());
            System.out.println("👉 该平台消耗记录数：" + platformTargetList.size());

            // 对单个平台做完整聚合
            List<NowDoubleSelfEntity> platformStats = buildPlatformDoubleSelfStat(
                    platform,
                    platformSelfList,
                    userMap,
                    platformTargetList,
                    secondLevelMap
            );

            System.out.println("✅ 平台[" + platform + "] 聚合完成，生成记录数：" + platformStats.size());
            result.addAll(platformStats);
        }

        return result;
    }

    /**
     * 对「某一个平台」做完整的双月聚合：
     *  - 入参只包含该平台的操作记录 / 消耗记录
     *  - 输出仍然是 List<NowDoubleSelfEntity>（平台字段直接用形参 platform）
     */
    private List<NowDoubleSelfEntity> buildPlatformDoubleSelfStat(
            String platform,
            List<SelfEntity> platformSelfList,
            Map<String, ManagementEntity> userMap,
            List<TargetDetailEntity> platformTargetList,
            Map<String, String> secondLevelMap
    ) {

        // 3.x 第一阶段：从操作记录基表中做“操作数 + 自运营操作数”的统计
        //    维度：subAccountId + belongMonth（所属双月），平台已通过参数固定
        Map<GroupKey, AggBucket> aggMap = new LinkedHashMap<>();

        if (platformSelfList != null) {
            for (SelfEntity rec : platformSelfList) {

                // 先解析 operateTime，只要能解析，就用来建桶 & 更新 latestOpDate
                LocalDateTime operateDateTime = parseOperateTime(rec.getOperateTime());
                if (operateDateTime == null) {
                    // 时间解析失败，跳过避免污染统计
                    continue;
                }
                LocalDate opDate = operateDateTime.toLocalDate();

                // 计算所属双月（中文格式：2025年11-12月）
                String belongMonth = calcBelongMonth(opDate);

                // 构造聚合 key（平台使用方法入参，避免 SelfEntity 里 platform 乱七八糟干扰）
                GroupKey key = new GroupKey(platform, rec.getSubAccountId(), belongMonth);

                // 取出或新建聚合桶
                AggBucket bucket = aggMap.computeIfAbsent(key, k -> {
                    AggBucket b = new AggBucket();
                    b.setPlatform(platform);
                    b.setSubAccountId(rec.getSubAccountId());
                    b.setSubAccountName(rec.getSubAccountName());
                    b.setAdvertiserName(rec.getAdvertiserName());
                    b.setBelongMonth(belongMonth);
                    return b;
                });

                // ==== 关键改动：登录/附身登录不计入操作数，但依然保留这条记录 ====
                String operateType = rec.getOperateType();
                boolean countable = !("附身登录".equals(operateType) || "登录".equals(operateType));

                if (countable) {
                    bucket.setTotalOperateCount(bucket.getTotalOperateCount() + 1);

                    // 自运营操作
                    if (isSelfOperate(rec, opDate, userMap)) {
                        bucket.setSelfOperateCount(bucket.getSelfOperateCount() + 1);
                    }

                    // ⭐ 新增：内部操作
                    if (isInternalOperate(rec, userMap)) {
                        bucket.setInternalOperateCount(bucket.getInternalOperateCount() + 1);
                    }
                }


                // 不管是否计数，都要更新最新日期（用于统计周期的“结束时间”）
                LocalDate latest = bucket.getLatestOpDate();
                if (latest == null || opDate.isAfter(latest)) {
                    bucket.setLatestOpDate(opDate);
                }
            }
        }


        System.out.println("🔢 平台[" + platform + "] 聚合后子账户+双月维度数量：" + aggMap.size());

        // 4.x 第二阶段：根据消耗表计算 consume / consumeRate（在“同平台”内算）
        if (platformTargetList != null && !platformTargetList.isEmpty()) {

            // 4.1 对每个桶单独计算其双月内消耗
            for (AggBucket b : aggMap.values()) {
                LocalDate start = calcDoubleMonthStart(b.getBelongMonth());
                LocalDate end = calcDoubleMonthEnd(b.getBelongMonth());

                double sumConsume = 0.0;
                for (TargetDetailEntity t : platformTargetList) {

                    // 子账号匹配
                    if (!Objects.equals(t.getVirtualSellerId(), b.getSubAccountId())) {
                        continue;
                    }

                    // 日期匹配（在双月区间内）
                    LocalDate dateKey = t.getDateKey();
                    if (dateKey == null) {
                        continue;
                    }
                    if (dateKey.isBefore(start) || dateKey.isAfter(end)) {
                        continue;
                    }

                    // 累加消耗
                    if (t.getJjCashAmount() != null) {
                        sumConsume += t.getJjCashAmount().doubleValue();
                    }
                }
                b.setConsume(sumConsume);
            }

            // 4.2 按「平台 + belongMonth」汇总所有子账户的总消耗，用于计算消耗占比
            Map<String, Double> monthTotalConsume = new HashMap<>();
            for (AggBucket b : aggMap.values()) {
                // key 只用 belongMonth 也行，因为当前方法已经限定单个平台；
                // 为了更直观，这里还是拼上平台。
                String key = platform + "|" + b.getBelongMonth();
                monthTotalConsume.merge(key, b.getConsume(), Double::sum);
            }

            // 4.3 计算每个桶的消耗占比（同平台+同双月内）
            for (AggBucket b : aggMap.values()) {
                String key = platform + "|" + b.getBelongMonth();
                double total = monthTotalConsume.getOrDefault(key, 0.0);
                if (total > 0) {
                    b.setConsumeRate(b.getConsume() / total);
                } else {
                    b.setConsumeRate(0.0);
                }
            }
        }

        // 5.x 第三阶段：转成 NowDoubleSelfEntity，补全 tag / secondLevelName 等字段
        List<NowDoubleSelfEntity> result = new ArrayList<>();
        for (AggBucket b : aggMap.values()) {

            NowDoubleSelfEntity e = new NowDoubleSelfEntity();

            // 维度字段
            e.setPlatform(b.getPlatform());
            e.setSubAccountId(b.getSubAccountId());
            e.setSubAccountName(b.getSubAccountName());
            e.setAdvertiserName(b.getAdvertiserName());
            e.setBelongMonth(b.getBelongMonth());

            // 统计周期：双月起始日 00:00:00
            LocalDate startDate = calcDoubleMonthStart(b.getBelongMonth());
            LocalDate latestDate = b.getLatestOpDate();

            // 如果该双月没有操作记录，则 latest 就用双月截止日
            if (latestDate == null) {
                latestDate = calcDoubleMonthEnd(b.getBelongMonth());
            }

            // 输出格式：2025-11-01 至 2025-11-24
            e.setOperateTime(startDate + " 至 " + latestDate);


            // 操作数
            e.setTotalOperateCount(b.getTotalOperateCount());
            e.setSelfOperateCount(b.getSelfOperateCount());
            e.setInternalOperateCount(b.getInternalOperateCount());

            int total = b.getTotalOperateCount();
            int self = b.getSelfOperateCount();
            int internal = b.getInternalOperateCount();

            if (total > 0) {
                // ⭐ 使用率 = 自运营操作数 / 总操作数
                BigDecimal usageRate = BigDecimal
                        .valueOf(self)
                        .divide(BigDecimal.valueOf(total), 6, RoundingMode.HALF_UP);
                e.setUsageRate(usageRate);

                // ⭐ 自运营率（新定义）= (自运营 + 内部) / 总操作数
                BigDecimal selfRate = BigDecimal
                        .valueOf(self + internal)
                        .divide(BigDecimal.valueOf(total), 6, RoundingMode.HALF_UP);
                e.setSelfOperateRate(selfRate);
            } else {
                e.setUsageRate(BigDecimal.ZERO);
                e.setSelfOperateRate(BigDecimal.ZERO);
            }


            // 消耗（double → BigDecimal）
            e.setConsume(BigDecimal.valueOf(b.getConsume()));

            // 消耗占比（double → BigDecimal）
            e.setConsumeRate(BigDecimal.valueOf(b.getConsumeRate()));

            // 二代名称
            if (b.getAdvertiserName() != null) {

                // ⚡ 匹配前做括号统一
                String adv = normalizeName(b.getAdvertiserName());

                e.setSecondLevelName(
                        secondLevelMap.getOrDefault(adv, null)
                );
            }


            // 标签判断（selfOperateRate >= 0.9）
            if (e.getSelfOperateRate() != null &&
                    e.getSelfOperateRate().compareTo(BigDecimal.valueOf(0.9)) >= 0) {
                e.setTag("自运营");
            } else {
                e.setTag("非自运营");
            }

            result.add(e);
        }


        return result;
    }

    // ========================================================================
    //  辅助方法：时间解析 / 双月计算 / 自运营判定 / weekStatus 逻辑
    // ========================================================================

    /**
     * 将 operateTime（字符串）解析为 LocalDateTime
     * 期望格式：yyyy-MM-dd HH:mm:ss
     */
    private LocalDateTime parseOperateTime(String operateTime) {
        if (operateTime == null || operateTime.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(operateTime, DATETIME_FMT);
        } catch (Exception e) {
            // 避免异常打断流程，解析失败视为无效记录
            return null;
        }
    }

    /**
     * 计算所属双月（中文形式）：例如 2025-11-19 → 2025年11-12月
     */
    private String calcBelongMonth(LocalDate date) {
        int year = date.getYear();
        int month = date.getMonthValue();

        int start;
        int end;
        if (month == 1 || month == 2) {
            start = 1; end = 2;
        } else if (month == 3 || month == 4) {
            start = 3; end = 4;
        } else if (month == 5 || month == 6) {
            start = 5; end = 6;
        } else if (month == 7 || month == 8) {
            start = 7; end = 8;
        } else if (month == 9 || month == 10) {
            start = 9; end = 10;
        } else {
            start = 11; end = 12;
        }

        return String.format("%d年%02d-%02d月", year, start, end);
    }

    /**
     * 双月起始日：2025年11-12月 → 2025-11-01
     */
    private LocalDate calcDoubleMonthStart(String belongMonthZh) {
        // belongMonthZh 形如 "2025年11-12月"
        String yearStr = belongMonthZh.substring(0, 4);
        String months = belongMonthZh.substring(5, 10); // "11-12"
        String startMonth = months.substring(0, 2);
        return LocalDate.parse(yearStr + "-" + startMonth + "-01");
    }

    /**
     * 双月结束日：2025年11-12月 → 2025-12-31
     */
    private LocalDate calcDoubleMonthEnd(String belongMonthZh) {
        String yearStr = belongMonthZh.substring(0, 4);
        String months = belongMonthZh.substring(5, 10); // "11-12"
        String endMonth = months.substring(3, 5);
        LocalDate firstDay = LocalDate.parse(yearStr + "-" + endMonth + "-01");
        return firstDay.withDayOfMonth(firstDay.lengthOfMonth());
    }

    /**
     * 判定「客户自运营操作」：
     *
     * 条件：
     *  1）operator 在 xhs_User_Management 中（由 userMap 提供）
     *  2）authStatus = "已实名"
     *  3）weekStatusJson 对应周为 1（或未配置视为达标）
     *  4）is_our = 1  （1 = 客户自运营；0 = 内部）
     */
    private boolean isSelfOperate(SelfEntity rec,
                                  LocalDate opDate,
                                  Map<String, ManagementEntity> userMap) {

        String operator = rec.getOperator();
        if (operator == null || operator.isBlank()) {
            return false;
        }

        ManagementEntity user = userMap.get(operator.trim());
        if (user == null) {
            return false;
        }

        // ① 必须已实名
        if (!"已实名".equals(user.getAuthStatus())) {
            return false;
        }

        // ② 必须是 is_our = 1（客户自运营）
        if (user.getIsOur() == null || user.getIsOur() != 1) {
            return false;
        }

        // ③ 周状态达标
        return checkWeekStatus(opDate, user.getWeekStatusJson());
    }


    private boolean isInternalOperate(SelfEntity rec,
                                      Map<String, ManagementEntity> userMap) {
        String operator = rec.getOperator();
        if (operator == null || operator.isBlank()) {
            return false;
        }

        ManagementEntity user = userMap.get(operator.trim());
        if (user == null) {
            return false;
        }

        // ⭐ isOur = 0 才是内部操作
        return user.getIsOur() != null && user.getIsOur() == 0;
    }


    /**
     * weekStatusJson 判断逻辑（同时兼容两种格式）：
     *
     * 1）新结构（你 Entity 里注释的）：
     *      {
     *          "1": 1,
     *          "2": 0,
     *          ...
     *      }
     *    - key = weekNo（业务周，从 2026-01-01 开始第 1 周）
     *    - val = 1 表示该周达标
     *    - 若 opDate 对应的 weekNo 存在且值为 1 → true
     *    - 若存在但值为 0 → false
     *    - 若不存在 → true（视为达成）
     *
     * 2）你之前举例的“日期区间”写法（兼容老数据）：
     *      {
     *        "2025-11-03 —— 2025-11-09": 1,
     *        "2025-11-10 —— 2025-11-16": 1
     *      }
     *    - 若 opDate 落在某个区间：
     *          - 该区间 value = 1 → true
     *          - 否则 → false
     *    - 若不落在任何区间 → true
     */
    private boolean checkWeekStatus(LocalDate opDate, String weekStatusJson) {


        if (weekStatusJson == null || weekStatusJson.isBlank()) {
            // 没有任何配置，按你的规则：视为“也达成该条件”
            return true;
        }

        JSONObject jsonObj;
        try {
            jsonObj = JSON.parseObject(weekStatusJson);
        } catch (Exception e) {
            // JSON 解析失败，为避免错误放大，采用“视为达成”的宽松策略
            return true;
        }

        boolean hitAnyConfig = false;
        boolean pass = false;

        for (String key : jsonObj.keySet()) {
            Object val = jsonObj.get(key);

            // 情况 A：key 里包含 "——" → 视为日期区间
            if (key.contains("——")) {
                String[] parts = key.split("——");
                if (parts.length != 2) {
                    continue;
                }
                String startStr = parts[0].trim();
                String endStr = parts[1].trim();

                try {
                    LocalDate startDate = LocalDate.parse(startStr);
                    LocalDate endDate = LocalDate.parse(endStr);

                    if (!opDate.isBefore(startDate) && !opDate.isAfter(endDate)) {
                        hitAnyConfig = true;
                        int intVal = parseInt(val);
                        pass = (intVal == 1);
                        break;
                    }
                } catch (Exception e) {
                    // 单条配置格式异常，忽略
                }

            } else {
                // 情况 B：weekNo 写法（"1", "2", ...）
                // 先根据 opDate 计算其 weekNo，然后匹配对应 key
                if (opDate.isBefore(WEEK_BASE_DATE)) {
                    // 在业务周起点之前，没有 weekNo 配置，交给后面的“未命中配置 → true”
                    continue;
                }

                long days = ChronoUnit.DAYS.between(WEEK_BASE_DATE, opDate);

                long weekNo;
                if (days <= 3) {
                    // 2026-01-01 ~ 01-04
                    weekNo = 1;
                } else {
                    // 从 01-05 开始，每 7 天一周
                    weekNo = (days - 4) / 7 + 2;
                }

                String targetKey = String.valueOf(weekNo);
                if (!targetKey.equals(key)) {
                    // 不是当前日期对应的 weekNo，跳过
                    continue;
                }

                hitAnyConfig = true;
                int intVal = parseInt(val);
                pass = (intVal == 1);
                break;
            }
        }

        // 若命中了某个配置区间 / weekNo，以配置为准
        if (hitAnyConfig) {
            return pass;
        }

        // 若未命中任何配置：按你的规则 → 视为“达成条件”
        return true;
    }

    /**
     * 将 Object 尝试解析为 int，失败则返回 0
     */
    private int parseInt(Object val) {
        if (val instanceof Number) {
            return ((Number) val).intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(val));
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * 将中文全角括号（ ）替换为英文半角括号()
     */
    private String normalizeName(String name) {
        if (name == null) return null;

        return name.replace("（", "(")
                .replace("）", ")")
                .replace("\u00A0", "")    // 不换行空格
                .replace("\u200B", "")    // 零宽空格
                .trim();
    }


    /**
     * 安全 trim：null 或空串返回 null
     */
    private String safeTrim(String s) {
        if (s == null) {
            return null;
        }
        String r = s.trim();
        return r.isEmpty() ? null : r;
    }

    // ========================================================================
    //  内部聚合数据结构
    // ========================================================================

    /**
     * 聚合 key：平台 + 子账户ID + 所属双月
     */
    @Data
    private static class GroupKey {
        private final String platform;
        private final String subAccountId;
        private final String belongMonth;
    }

    /**
     * 聚合桶：在内存中累积各种指标
     */
    @Data
    private static class AggBucket {
        // 维度字段
        private String platform;
        private String subAccountName;
        private String subAccountId;
        private String advertiserName;
        private String belongMonth;

        // 操作统计
        private int selfOperateCount = 0;
        private int totalOperateCount = 0;


        private int internalOperateCount = 0;

        // 消耗 & 占比
        private double consume = 0.0;
        private double consumeRate = 0.0;

        // 二代名称（由主体名称映射而来）
        private String secondLevelName;

        private LocalDate latestOpDate;

    }
}
