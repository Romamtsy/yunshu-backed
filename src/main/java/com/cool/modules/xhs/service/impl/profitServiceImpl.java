package com.cool.modules.xhs.service.impl;

import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.xhs.entity.*;
import com.cool.modules.xhs.mapper.profitMapper;
import com.cool.modules.xhs.service.*;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

/**
 * 小红书-利润表（看板聚合实现）
 */
@Service
public class profitServiceImpl
        extends BaseServiceImpl<profitMapper, profitEntity>
        implements profitService {

    @Autowired
    private TuAmountService tuAmountService;

    @Autowired
    private RealAchievementService realAchievementService;

    @Autowired
    private AchievementService achievementService;

    @Autowired
    private BimonthlyGoalService bimonthlyGoalService;

    @Autowired
    private FlowCustomerService flowCustomerService;

    @Autowired
    private NewOpenService newOpenService;

    @Autowired
    private NowDoubleSelfService nowDoubleSelfService;

    // =====================================================
    // 利润表构建（物化）
    // =====================================================

    @Override
    public void buildProfit() {

        // 1️⃣ 清空旧数据
        this.remove(QueryWrapper.create().from(profitEntity.class).where("1 = 1"));

        LocalDate start = LocalDate.of(2024, 11, 1);
        LocalDate today = LocalDate.now();

        List<String> periods = buildBimonthPeriods(start, today);

        // 2️⃣ 先插入骨架（必须设置 bimonthPeriod）
        List<profitEntity> batch = new ArrayList<>();
        for (String period : periods) {
            profitEntity p = new profitEntity();
            p.setBimonthPeriod(period);

            // ✅ 新增预估吐点字段后：这里都置 0
            p.setRealOutPointRate(BigDecimal.ZERO);

            p.setRealPointAmount(BigDecimal.ZERO);
            p.setEstimatePointAmount(BigDecimal.ZERO);
            p.setBimonthProfit(BigDecimal.ZERO);
            batch.add(p);
        }

        if (!batch.isEmpty()) {
            this.saveBatch(batch, 200);
        }

        // =================================================
        // 3️⃣ 实际拿点（先算出来，后面吐点要用 realPointMap 判断账期）
        // =================================================
        Map<String, BigDecimal> realPointMap = new HashMap<>();
        for (RealAchievementEntity e : realAchievementService.list()) {
            if (e.getPeriod() == null) continue;

            // ⭐ 关键：统一双月格式
            String period = normalizeBimonth(e.getPeriod());
            if (period == null) continue;

            realPointMap.put(
                    period,
                    realPointMap.getOrDefault(period, BigDecimal.ZERO)
                            .add(safe(e.getTotalRebateAmount()))
            );
        }

        for (Map.Entry<String, BigDecimal> entry : realPointMap.entrySet()) {
            profitEntity update = new profitEntity();
            update.setRealPointAmount(entry.getValue());

            this.update(
                    update,
                    QueryWrapper.create()
                            .from(profitEntity.class)
                            .eq("bimonth_period", entry.getKey())
            );
        }


        // 4️⃣ 吐点（真实吐点：全部都是事实发生，不分预估/实际）
        Map<String, BigDecimal> tuMap = new HashMap<>();
        List<TuAmountEntity> tuList =
                tuAmountService.list(QueryWrapper.create().ge("date_key", start));

        for (TuAmountEntity e : tuList) {
            if (e.getDateKey() == null) continue;

            String period = calcBimonthPeriod(e.getDateKey());
            BigDecimal tu = safe(e.getTotalAmount());

            tuMap.put(period, tuMap.getOrDefault(period, BigDecimal.ZERO).add(tu));
        }

        for (Map.Entry<String, BigDecimal> entry : tuMap.entrySet()) {

            profitEntity update = new profitEntity();
            update.setRealOutPointRate(entry.getValue());

            this.update(
                    update,
                    QueryWrapper.create()
                            .from(profitEntity.class)
                            .eq("bimonth_period", entry.getKey())
            );
        }


        // =================================================
// 4️⃣.5 双月消耗（账期口径，不分真实 / 预估）
// =================================================
        Map<String, BigDecimal> consumeMap = new HashMap<>();

        QueryWrapper consumeQw = QueryWrapper.create()
                .select(
                        "date_key",
                        "SUM(jj_cash_amount) AS consume"
                )
                .from("xhs_target_detail")
                .groupBy("date_key");

        List<Map> consumeRows =
                this.getMapper().selectListByQueryAs(consumeQw, Map.class);

        for (Map row : consumeRows) {

            LocalDate date =
                    ((java.sql.Date) row.get("date_key")).toLocalDate();

            String period = calcBimonthPeriod(date);
            BigDecimal consume = safe((BigDecimal) row.get("consume"));

            consumeMap.put(
                    period,
                    consumeMap.getOrDefault(period, BigDecimal.ZERO)
                            .add(consume)
            );
        }

// 写回 profit 表
        for (Map.Entry<String, BigDecimal> entry : consumeMap.entrySet()) {

            profitEntity update = new profitEntity();
            update.setBimonthConsume(entry.getValue());

            this.update(
                    update,
                    QueryWrapper.create()
                            .from(profitEntity.class)
                            .eq("bimonth_period", entry.getKey())
            );
        }



        // =================================================
        // 5️⃣ 预估拿点（补没有真实的）
        // =================================================
        Set<String> realPeriods = realPointMap.keySet();
        Map<String, BigDecimal> estimateMap = new HashMap<>();

        for (AchievementEntity e : achievementService.list()) {
            if (e.getCycle() == null) continue;

            String cycle = normalizeBimonth(e.getCycle());
            if (cycle == null || realPeriods.contains(cycle)) continue;

            estimateMap.put(
                    cycle,
                    estimateMap.getOrDefault(cycle, BigDecimal.ZERO)
                            .add(safe(e.getMoney()))
            );
        }


        for (Map.Entry<String, BigDecimal> entry : estimateMap.entrySet()) {
            profitEntity update = new profitEntity();
            update.setEstimatePointAmount(entry.getValue());

            this.update(
                    update,
                    QueryWrapper.create()
                            .from(profitEntity.class)
                            .eq("bimonth_period", entry.getKey())
            );
        }

        // 6️⃣ 利润（表内统一口径）
        // - 双月行利润 = 实际拿点 + 预估拿点 - 该双月真实吐点
        // - KPI 层再按“已出 / 预估 / 总体”重新组合
        List<profitEntity> all = this.list();
        for (profitEntity p : all) {

            BigDecimal realTake = safe(p.getRealPointAmount());
            BigDecimal estimateTake = safe(p.getEstimatePointAmount());
            BigDecimal realGive = safe(p.getRealOutPointRate());

            // ⭐ 表内双月利润统一按：真实拿点 + 预估拿点 - 真实吐点
            // （这符合你“模块三吐点用模块一吐点”的规则）
            BigDecimal profit = realTake
                    .add(estimateTake)
                    .subtract(realGive);

            profitEntity update = new profitEntity();
            update.setBimonthProfit(profit);

            this.update(
                    update,
                    QueryWrapper.create()
                            .from(profitEntity.class)
                            .eq("bimonth_period", p.getBimonthPeriod())
            );
        }
    }

    // =====================================================
    // KPI 汇总
    // =====================================================

    @Override
    public Map<String, BigDecimal> summary() {

        QueryWrapper qw = QueryWrapper.create()
                .select(
                        "SUM(real_point_amount) AS realPointAmount",
                        "SUM(real_out_point_rate) AS realOutPointRate",
                        "SUM(estimate_point_amount) AS estimatePointAmount",
                        "SUM(bimonth_profit) AS bimonthProfit"
                )
                .from(profitEntity.class);

        Map<String, Object> row =
                safeRow(this.getMapper().selectOneByQueryAs(qw, Map.class));

        Map<String, BigDecimal> result = new HashMap<>();
        result.put("realPointAmount", safe((BigDecimal) row.get("realPointAmount")));
        result.put("realOutPointRate", safe((BigDecimal) row.get("realOutPointRate")));
        result.put("estimatePointAmount", safe((BigDecimal) row.get("estimatePointAmount")));
        result.put("bimonthProfit", safe((BigDecimal) row.get("bimonthProfit")));
        return result;
    }

    public Map<String, Object> summaryWithPeriod() {

        // 1️⃣ 拿全量双月利润表
        List<profitEntity> list = this.list();

        Set<String> realPeriods = new HashSet<>();
        Set<String> estimatePeriods = new HashSet<>();

        for (profitEntity p : list) {
            if (safe(p.getRealPointAmount()).compareTo(BigDecimal.ZERO) > 0) {
                realPeriods.add(p.getBimonthPeriod());
            }
            if (safe(p.getEstimatePointAmount()).compareTo(BigDecimal.ZERO) > 0) {
                estimatePeriods.add(p.getBimonthPeriod());
            }
        }

        String realDesc = buildPeriodDesc(realPeriods);
        String estimateDesc = buildPeriodDesc(estimatePeriods);

        // 2️⃣ 原来的金额汇总（复用你现成逻辑）
        Map<String, BigDecimal> data = summary();

        BigDecimal realTake = data.getOrDefault("realPointAmount", BigDecimal.ZERO);
        BigDecimal realGive = data.getOrDefault("realOutPointRate", BigDecimal.ZERO);
        BigDecimal estimateTake = data.getOrDefault("estimatePointAmount", BigDecimal.ZERO);

        // ===== 仅用于「未出预估」展示的真实吐点 =====
        BigDecimal estimateGive = BigDecimal.ZERO;

        for (profitEntity p : list) {
            if (estimatePeriods.contains(p.getBimonthPeriod())) {
                estimateGive = estimateGive.add(
                        safe(p.getRealOutPointRate())
                );
            }
        }

        // ===== 新增：已出实际对应的真实吐点 =====
        BigDecimal actualGive = BigDecimal.ZERO;

        for (profitEntity p : list) {
            if (realPeriods.contains(p.getBimonthPeriod())) {
                actualGive = actualGive.add(
                        safe(p.getRealOutPointRate())
                );
            }
        }

        // ===== 新增：双月消耗汇总（账期口径）=====
        BigDecimal actualConsume = BigDecimal.ZERO;
        BigDecimal estimateConsume = BigDecimal.ZERO;

        for (profitEntity p : list) {

            BigDecimal consume = safe(p.getBimonthConsume());

            if (realPeriods.contains(p.getBimonthPeriod())) {
                actualConsume = actualConsume.add(consume);
            }

            if (estimatePeriods.contains(p.getBimonthPeriod())) {
                estimateConsume = estimateConsume.add(consume);
            }
        }


        Map<String, Object> result = new HashMap<>();

        result.put("actual", Map.of(
                "takeAmount", realTake,
                "giveAmount", actualGive,
                "profitAmount", realTake.subtract(actualGive),
                "periodDesc", realDesc,
                "consumeAmount", actualConsume
        ));



        result.put("estimate", Map.of(
                "takeAmount", estimateTake,
                "giveAmount", estimateGive,
                "profitAmount", estimateTake.subtract(estimateGive),
                "periodDesc", estimateDesc,
                "consumeAmount", estimateConsume
        ));



        result.put("total", Map.of(
                "takeAmount", realTake.add(estimateTake),
                "giveAmount", realGive,
                "profitAmount",
                realTake.add(estimateTake).subtract(realGive),
                "periodDesc", "实际：" + realDesc + "；预估：" + estimateDesc,
                "consumeAmount", actualConsume.add(estimateConsume)

        ));



        return result;
    }


    // =====================================================
    // 双月任务达成（唯一接口）
    // =====================================================

    @Override
    public List<Map<String, Object>> bimonthTaskProgress() {

        // key = 双月，value = 该双月下需要剔除的广告主
        Map<String, Map<String, Boolean>> flowMapByCycle = new HashMap<>();

        // 1️⃣ 按 date_key + advertiser 聚合每日消耗
        QueryWrapper qw = QueryWrapper.create()
                .select(
                        "date_key",
                        "brand_company_name",
                        "SUM(jj_cash_amount) AS current"
                )
                .from("xhs_target_detail")
                .where("date_key IS NOT NULL")
                .groupBy("date_key", "brand_company_name");

        List<Map> rows =
                this.getMapper().selectListByQueryAs(qw, Map.class);

        // 2️⃣ 再按“双月”二次聚合（剔除各自双月的流转客户）
        Map<String, BigDecimal> bimonthSumMap = new HashMap<>();

        for (Map row : rows) {

            String advertiser = (String) row.get("brand_company_name");
            if (advertiser == null) continue;

            LocalDate date =
                    ((java.sql.Date) row.get("date_key")).toLocalDate();

            // ⭐ 该条消耗所属的双月
            String cycle = calcBimonthPeriod(date);

            // ⭐ 懒加载该双月的流转名单
            Map<String, Boolean> flowMap =
                    flowMapByCycle.computeIfAbsent(
                            cycle,
                            this::loadFlowMap
                    );

            // ⭐ 剔除该双月下的流转客户
            if (flowMap.getOrDefault(advertiser.trim(), false)) {
                continue;
            }

            BigDecimal current = safe((BigDecimal) row.get("current"));

            bimonthSumMap.put(
                    cycle,
                    bimonthSumMap.getOrDefault(cycle, BigDecimal.ZERO)
                            .add(current)
            );
        }

        // 3️⃣ 组装返回
        List<Map<String, Object>> result = new ArrayList<>();

        for (Map.Entry<String, BigDecimal> entry : bimonthSumMap.entrySet()) {

            String twoMonth = entry.getKey();
            BigDecimal current = entry.getValue();
            BigDecimal target = bimonthlyGoalService.getTargetByPeriod(twoMonth);

            BigDecimal rate = BigDecimal.ZERO;
            if (target.compareTo(BigDecimal.ZERO) > 0) {
                rate = current
                        .divide(target, 4, RoundingMode.HALF_UP)
                        .multiply(BigDecimal.valueOf(100));
            }

            Map<String, Object> item = new HashMap<>();
            item.put("twoMonth", twoMonth);
            item.put("current", current);
            item.put("target", target);
            item.put("rate", rate);

            result.add(item);
        }

        result.sort(Comparator.comparing(m -> (String) m.get("twoMonth")));
        return result;
    }



    // =====================================================
    // 工具方法
    // =====================================================

    private BigDecimal safe(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private Map<String, Object> safeRow(Map<String, Object> row) {
        return row == null ? Collections.emptyMap() : row;
    }

    private List<String> buildBimonthPeriods(LocalDate start, LocalDate end) {
        List<String> periods = new ArrayList<>();
        LocalDate cursor = start.withDayOfMonth(1);
        if (cursor.getMonthValue() % 2 == 0) cursor = cursor.minusMonths(1);

        while (!cursor.isAfter(end)) {
            periods.add(calcBimonthPeriod(cursor));
            cursor = cursor.plusMonths(2);
        }
        return periods;
    }
    /**
     * 根据双月集合生成展示用周期描述
     * 例：
     * - [2025年01-02月] → 2025年01-02月
     * - [2024年11-12月, 2025年01-02月] → 2024年11-12月 ～ 2025年01-02月
     */
    private String buildPeriodDesc(Set<String> periods) {
        if (periods == null || periods.isEmpty()) {
            return "—";
        }
        if (periods.size() == 1) {
            return periods.iterator().next();
        }
        TreeSet<String> sorted = new TreeSet<>(periods);
        return sorted.first() + " ～ " + sorted.last();
    }



    /**
     * 将各种历史双月格式统一为：yyyy年MM月-MM月
     *
     * 支持格式示例：
     * - 2025_m3_4
     * - 2025_m03_04
     * - 2025年5月-6月
     * - 2025年05-06月
     * - 2025年09-10月
     * - 2025年9-10月
     */
    private String normalizeBimonth(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }

        raw = raw.trim();

        // 1️⃣ 2025_m3_4 / 2025_m03_04
        if (raw.matches("\\d{4}_m\\d{1,2}_\\d{1,2}")) {
            String[] arr = raw.split("_m|_");
            int year = Integer.parseInt(arr[0]);
            int start = Integer.parseInt(arr[1]);
            int end = Integer.parseInt(arr[2]);
            return formatBimonth(year, start, end);
        }

        // 2️⃣ 2025年5月-6月 / 2025年05-06月 / 2025年9-10月
        if (raw.matches("\\d{4}年\\d{1,2}月-\\d{1,2}月")
                || raw.matches("\\d{4}年\\d{1,2}-\\d{1,2}月")) {

            String tmp = raw
                    .replace("年", "-")
                    .replace("月", "");

            String[] parts = tmp.split("-");
            int year = Integer.parseInt(parts[0]);
            int start = Integer.parseInt(parts[1]);
            int end = Integer.parseInt(parts[2]);

            return formatBimonth(year, start, end);
        }

        // 3️⃣ 已经是标准格式：2025年09月-10月
        if (raw.matches("\\d{4}年\\d{2}月-\\d{2}月")) {
            return raw;
        }

        // 4️⃣ 兜底：识别失败，直接返回原值（方便你后续排查）
        return raw;
    }

    private String formatBimonth(int year, int startMonth, int endMonth) {
        return String.format(
                "%d年%02d月-%02d月",
                year,
                startMonth,
                endMonth
        );
    }

    private String calcBimonthPeriod(LocalDate date) {
        int year = date.getYear();
        int month = date.getMonthValue();
        int startMonth = (month % 2 == 1) ? month : month - 1;
        int endMonth = startMonth + 1;
        return String.format("%d年%02d月-%02d月", year, startMonth, endMonth);
    }

    private String getPrevBimonth(String current) {
        String[] parts = current
                .replace("年", "-")
                .replace("月", "")
                .split("-");

        int year = Integer.parseInt(parts[0]);
        int start = Integer.parseInt(parts[1]) - 2;
        if (start <= 0) {
            start += 12;
            year--;
        }
        return String.format("%d年%02d月-%02d月", year, start, start + 1);
    }


    @Override
    public Map<String, Object> bimonthTaskDetail(String bimonthPeriod) {

        if (bimonthPeriod == null || bimonthPeriod.isBlank()) {
            return Collections.emptyMap();
        }

        String prevBimonth = getPrevBimonth(bimonthPeriod);

        // ===== 解析上双月起止日期 =====
        String[] prevParts = prevBimonth
                .replace("年", "-")
                .replace("月", "")
                .split("-");

        int prevYear = Integer.parseInt(prevParts[0]);
        int prevStartMonth = Integer.parseInt(prevParts[1]);
        int prevEndMonth = Integer.parseInt(prevParts[2]);

        LocalDate prevStartDate = LocalDate.of(prevYear, prevStartMonth, 1);
        LocalDate prevEndDate = LocalDate.of(
                prevYear,
                prevEndMonth,
                LocalDate.of(prevYear, prevEndMonth, 1).lengthOfMonth()
        );



        // =====================================================
        // 1️⃣ 解析双月起止日期
        // =====================================================
        String[] parts = bimonthPeriod
                .replace("年", "-")
                .replace("月", "")
                .split("-");

        int year = Integer.parseInt(parts[0]);
        int startMonth = Integer.parseInt(parts[1]);
        int endMonth = Integer.parseInt(parts[2]);

        LocalDate startDate = LocalDate.of(year, startMonth, 1);
        LocalDate endDate = LocalDate.of(
                year,
                endMonth,
                LocalDate.of(year, endMonth, 1).lengthOfMonth()
        );

        // =====================================================
        // 2️⃣ 用事实表最大 date_key 作为“当前进度日”
        // =====================================================
        QueryWrapper maxDateQw = QueryWrapper.create()
                .select("MAX(date_key) AS maxDate")
                .from("xhs_target_detail")
                .where("date_key BETWEEN ? AND ?", startDate, endDate);

        Map<String, Object> maxRow =
                this.getMapper().selectOneByQueryAs(maxDateQw, Map.class);

        LocalDate dataDate;
        if (maxRow != null && maxRow.get("maxDate") != null) {
            dataDate = ((java.sql.Date) maxRow.get("maxDate")).toLocalDate();
        } else {
            // 兜底：该双月一条数据都没有
            dataDate = startDate;
        }

        // =====================================================
        // 3️⃣ 计算节奏相关天数
        // =====================================================
        long daysTotal = startDate.until(endDate).getDays() + 1;

        long daysElapsed = startDate.until(dataDate).getDays() + 1;
        if (daysElapsed <= 0) {
            daysElapsed = 1;
        }

        long daysLeft = daysTotal - daysElapsed;
        if (daysLeft < 0) {
            daysLeft = 0;
        }

        // =====================================================
        // 4️⃣ 按广告主聚合已发生消耗（事实消耗）
        // =====================================================
        QueryWrapper qw = QueryWrapper.create()
                .select(
                        "brand_company_name AS advertiser",
                        "SUM(jj_cash_amount) AS consume"
                )
                .from("xhs_target_detail")
                .where("date_key BETWEEN ? AND ?", startDate, dataDate)
                .groupBy("brand_company_name");

        List<Map> rows =
                this.getMapper().selectListByQueryAs(qw, Map.class);

        if (rows == null || rows.isEmpty()) {
            return Map.of(
                    "dataDate", dataDate,
                    "daysLeft", daysLeft,
                    "list", Collections.emptyList()
            );
        }

        Map<String, BigDecimal> prevConsumeMap = new HashMap<>();

        QueryWrapper prevQw = QueryWrapper.create()
                .select(
                        "brand_company_name AS advertiser",
                        "SUM(jj_cash_amount) AS consume"
                )
                .from("xhs_target_detail")
                .where("date_key BETWEEN ? AND ?",
                        prevStartDate,
                        prevEndDate
                )
                .groupBy("brand_company_name");

        List<Map> prevRows =
                this.getMapper().selectListByQueryAs(prevQw, Map.class);

        for (Map r : prevRows) {
            prevConsumeMap.put(
                    ((String) r.get("advertiser")).trim(),
                    safe((BigDecimal) r.get("consume"))
            );
        }


        // =====================================================
        // 5️⃣ 双月总目标
        // =====================================================
        BigDecimal totalTarget =
                safe(bimonthlyGoalService.getTargetByPeriod(bimonthPeriod));

        // =====================================================
        // 6️⃣ 组装广告主级节奏预警数据
        // =====================================================
        List<Map<String, Object>> list = new ArrayList<>();

        for (Map row : rows) {

            String advertiser = ((String) row.get("advertiser")).trim();
            BigDecimal consume = safe((BigDecimal) row.get("consume"));

            // 日均消耗
            BigDecimal dailyAvg = consume
                    .divide(BigDecimal.valueOf(daysElapsed), 6, RoundingMode.HALF_UP);

            // 预测双月结束消耗
            BigDecimal forecastConsume = dailyAvg
                    .multiply(BigDecimal.valueOf(daysTotal));

            // ===== 上双月层级 =====
            BigDecimal prevTotal =
                    prevConsumeMap.getOrDefault(advertiser, BigDecimal.ZERO);

            String lastLevel = resolveLevel(prevTotal);
            BigDecimal levelTarget = resolveLevelTarget(lastLevel);

            // ===== 对标层级目标的完成率 =====
            BigDecimal forecastRate = BigDecimal.ZERO;
            if (levelTarget.compareTo(BigDecimal.ZERO) > 0) {
                forecastRate = forecastConsume
                        .divide(levelTarget, 4, RoundingMode.HALF_UP)
                        .multiply(BigDecimal.valueOf(100));
            }

            // ===== 是否跌破上双月层级 =====
            boolean levelWarning =
                    levelTarget.compareTo(BigDecimal.ZERO) > 0
                            && forecastConsume.compareTo(levelTarget) < 0;

            Map<String, Object> item = new HashMap<>();
            item.put("advertiser", advertiser);
            item.put("consume", consume);
            item.put("forecastConsume", forecastConsume);
            item.put("forecastRate", forecastRate);

            item.put("lastBimonthLevel", lastLevel);
            item.put("levelTarget", levelTarget);
            item.put("levelWarning", levelWarning);

            item.put("daysTotal", daysTotal);
            item.put("daysElapsed", daysElapsed);
            item.put("daysLeft", daysLeft);

            list.add(item);
        }


        // =====================================================
        // 7️⃣ 按预测完成率排序（高 → 低）
        // =====================================================
        list.sort((a, b) -> {
            boolean wa = Boolean.TRUE.equals(a.get("levelWarning"));
            boolean wb = Boolean.TRUE.equals(b.get("levelWarning"));

            // ① 先把预警的排前面
            if (wa != wb) {
                return wa ? -1 : 1;
            }

            // ② 再按完成率从低到高
            return safe((BigDecimal) a.get("forecastRate"))
                    .compareTo(safe((BigDecimal) b.get("forecastRate")));
        });


        // =====================================================
        // 8️⃣ 最终返回结构（给前端用）
        // =====================================================
        Map<String, Object> result = new HashMap<>();
        result.put("dataDate", dataDate);   // 数据最新日期
        result.put("daysLeft", daysLeft);   // 距离双月结束剩余天数
        result.put("list", list);           // 广告主节奏明细

        return result;
    }


    @Override
    public List<Map<String, Object>> consumeRank(String type) {

        // 1️⃣ 取最新日期（决定“当前周期”）
        QueryWrapper maxDateQw = QueryWrapper.create()
                .select("MAX(date_key) AS maxDate")
                .from("xhs_target_detail");

        Map<String, Object> maxRow =
                this.getMapper().selectOneByQueryAs(maxDateQw, Map.class);

        if (maxRow == null || maxRow.get("maxDate") == null) {
            return Collections.emptyList();
        }

        LocalDate maxDate =
                ((java.sql.Date) maxRow.get("maxDate")).toLocalDate();

        // 2️⃣ 算当前 / 上一个周期
        LocalDate curStart;
        LocalDate curEnd;
        LocalDate prevStart;
        LocalDate prevEnd;
        String periodLabel;

        if ("week".equals(type)) {

            // 当前周（周一～周日）
            curStart = maxDate.minusDays(maxDate.getDayOfWeek().getValue() - 1);
            curEnd = maxDate;

            prevStart = curStart.minusWeeks(1);
            prevEnd = curEnd.minusWeeks(1);

            LocalDate weekStart =
                    maxDate.minusDays(maxDate.getDayOfWeek().getValue() - 1);

            periodLabel = String.format(
                    "%s-%s",
                    weekStart,
                    maxDate
            );

        } else {

            // 当前双月
            int month = maxDate.getMonthValue();
            int startMonth = (month % 2 == 1) ? month : month - 1;
            int endMonth = startMonth + 1;

            curStart = LocalDate.of(maxDate.getYear(), startMonth, 1);
            curEnd = LocalDate.of(
                    maxDate.getYear(),
                    endMonth,
                    LocalDate.of(maxDate.getYear(), endMonth, 1).lengthOfMonth()
            );

            prevEnd = curStart.minusDays(1);
            prevStart = prevEnd.minusMonths(1).withDayOfMonth(1);

            LocalDate bimonthStart =
                    LocalDate.of(maxDate.getYear(), startMonth, 1);

            periodLabel = String.format(
                    "%s-%s",
                    bimonthStart,
                    maxDate
            );

        }

        // 3️⃣ 当前周期消耗
        Map<String, BigDecimal> curMap =
                aggregateConsume(curStart, curEnd);

        // 4️⃣ 上周期消耗
        Map<String, BigDecimal> prevMap =
                aggregateConsume(prevStart, prevEnd);

        // 5️⃣ 组装结果
        List<Map<String, Object>> result = new ArrayList<>();

        for (Map.Entry<String, BigDecimal> e : curMap.entrySet()) {

            String advertiser = e.getKey();
            BigDecimal curVal = safe(e.getValue());
            BigDecimal prevVal = safe(prevMap.get(advertiser));

            BigDecimal mom = BigDecimal.ZERO;
            if (prevVal.compareTo(BigDecimal.ZERO) > 0) {
                mom = curVal.subtract(prevVal)
                        .divide(prevVal, 4, RoundingMode.HALF_UP)
                        .multiply(BigDecimal.valueOf(100));
            }

            Map<String, Object> row = new HashMap<>();
            row.put("period", periodLabel);
            row.put("advertiser", advertiser);
            row.put("consume", curVal);
            row.put("mom", mom);

            result.add(row);
        }

        // 6️⃣ 按消耗倒序
        result.sort((a, b) ->
                safe((BigDecimal) b.get("consume"))
                        .compareTo(safe((BigDecimal) a.get("consume")))
        );

        return result;
    }

    private Map<String, BigDecimal> aggregateConsume(
            LocalDate start,
            LocalDate end
    ) {

        QueryWrapper qw = QueryWrapper.create()
                .select(
                        "brand_company_name AS advertiser",
                        "SUM(jj_cash_amount) AS consume"
                )
                .from("xhs_target_detail")
                .where("date_key BETWEEN ? AND ?", start, end)
                .groupBy("brand_company_name");

        List<Map> rows =
                this.getMapper().selectListByQueryAs(qw, Map.class);

        Map<String, BigDecimal> map = new HashMap<>();
        for (Map row : rows) {
            map.put(
                    (String) row.get("advertiser"),
                    safe((BigDecimal) row.get("consume"))
            );
        }
        return map;
    }

    @Override
    public Map<String, Object> consumeStructure() {

        // =====================================================
        // 1️⃣ 最新事实日期
        // =====================================================
        QueryWrapper maxDateQw = QueryWrapper.create()
                .select("MAX(date_key) AS maxDate")
                .from("xhs_target_detail");

        Map<String, Object> maxRow =
                this.getMapper().selectOneByQueryAs(maxDateQw, Map.class);

        if (maxRow == null || maxRow.get("maxDate") == null) {
            return Collections.emptyMap();
        }

        LocalDate maxDate =
                ((java.sql.Date) maxRow.get("maxDate")).toLocalDate();

        // =====================================================
        // 2️⃣ 当前双月周期
        // =====================================================
        int month = maxDate.getMonthValue();
        int startMonth = (month % 2 == 1) ? month : month - 1;

        LocalDate startDate =
                LocalDate.of(maxDate.getYear(), startMonth, 1);

        String cycle = calcBimonthPeriod(startDate);

        // =====================================================
        // 3️⃣ 加载【所有】自运营规则（不再用 belong_month）⭐
        // =====================================================
        List<NowDoubleSelfEntity> ruleEntities =
                nowDoubleSelfService.list();

        class SelfRule {
            String subAccountId;
            String platform;
            LocalDate start;
            LocalDate end;
            String tag;
        }

        List<SelfRule> rules = new ArrayList<>();

        for (NowDoubleSelfEntity e : ruleEntities) {

            if (e.getSubAccountId() == null
                    || e.getPlatform() == null
                    || e.getOperateTime() == null
                    || e.getTag() == null) {
                continue;
            }

            // operate_time: 2025-11-01 至 2025-12-15
            String[] parts = e.getOperateTime().split(" 至 ");
            if (parts.length != 2) continue;

            SelfRule r = new SelfRule();
            r.subAccountId = e.getSubAccountId().trim();
            r.platform = e.getPlatform().trim();
            r.start = LocalDate.parse(parts[0].trim());
            r.end   = LocalDate.parse(parts[1].trim());
            r.tag   = e.getTag().trim();

            rules.add(r);
        }

        // =====================================================
        // 4️⃣ 拉取事实消耗（行级，含 date_key）
        // =====================================================
        QueryWrapper consumeQw = QueryWrapper.create()
                .select(
                        "date_key",
                        "virtual_seller_id",
                        "platform",
                        "jj_cash_amount"
                )
                .from("xhs_target_detail")
                .where("date_key BETWEEN ? AND ?", startDate, maxDate);

        List<Map> rows =
                this.getMapper().selectListByQueryAs(consumeQw, Map.class);

        if (rows == null || rows.isEmpty()) {
            return Map.of(
                    "bimonthPeriod", cycle,
                    "self", Collections.emptyList()
            );
        }

        // =====================================================
        // 5️⃣ 行级判定：完全等价 SQL JOIN + BETWEEN ⭐
        // =====================================================
        BigDecimal selfSum = BigDecimal.ZERO;
        BigDecimal otherSum = BigDecimal.ZERO;

        for (Map row : rows) {

            LocalDate date =
                    ((java.sql.Date) row.get("date_key")).toLocalDate();

            String subAccountId = (String) row.get("virtual_seller_id");
            String platform = (String) row.get("platform");
            BigDecimal consume = safe((BigDecimal) row.get("jj_cash_amount"));

            if (subAccountId == null || platform == null) {
                otherSum = otherSum.add(consume);
                continue;
            }

            boolean isSelf = false;

            for (SelfRule r : rules) {

                if (!r.subAccountId.equals(subAccountId.trim())) continue;
                if (!r.platform.equals(platform.trim())) continue;

                // ⭐ 等价于 SQL 的 BETWEEN
                if (!date.isBefore(r.start) && !date.isAfter(r.end)) {
                    if ("自运营".equals(r.tag)) {
                        isSelf = true;
                    }
                    break;
                }
            }

            if (isSelf) {
                selfSum = selfSum.add(consume);
            } else {
                otherSum = otherSum.add(consume);
            }
        }
        BigDecimal totalConsume = BigDecimal.ZERO;
        for (Map row : rows) {
            totalConsume = totalConsume.add(
                    safe((BigDecimal) row.get("jj_cash_amount"))
            );
        }


        // =====================================================
// 6️⃣ 返回结构（结构分析完整返回）
// =====================================================
        List<Map<String, Object>> selfStructure = new ArrayList<>();

        if (selfSum.compareTo(BigDecimal.ZERO) > 0) {
            selfStructure.add(mapItem("自运营", selfSum));
        }
        if (otherSum.compareTo(BigDecimal.ZERO) > 0) {
            selfStructure.add(mapItem("非自运营", otherSum));
        }

        Map<String, Object> result = new HashMap<>();
        result.put("bimonthPeriod", cycle);

// ⭐ 四个结构，一个都不能少
        result.put("level", Map.of(
                "count", aggregateLevelStructure(startDate, maxDate),
                "amount", aggregateLevelAmountStructure(startDate, maxDate)
        ));

        result.put("type", Map.of(
                "count", aggregateTypeCountStructure(startDate, maxDate),
                "amount", aggregateTypeStructure(startDate, maxDate)
        ));

        result.put("self", Map.of(
                "count", aggregateSelfCountStructure(startDate, maxDate),
                "amount", selfStructure   // 你原来算好的金额
        ));

        result.put("selfLevel", Map.of(
                "count", aggregateSelfLevelCountStructure(startDate, maxDate),
                "amount", aggregateSelfLevelStructure(startDate, maxDate)
        ));

        result.put("totalAmount", totalConsume);

        return result;

    }




    /**
     * 层级占比（按“广告主双月消耗金额”分桶）
     * - 18w以下
     * - 18w-60w
     * - 60w以上
     *
     * 返回：[{name:"18w以下", value: xxx}, ...]
     */
    /**
     * 层级占比（按“广告主双月消耗金额”分桶）
     * ⚠️ value = 主体数量（不是金额）
     */
    private List<Map<String, Object>> aggregateLevelStructure(
            LocalDate start,
            LocalDate end
    ) {
        // 1️⃣ 按广告主聚合双月总消耗
        QueryWrapper qw = QueryWrapper.create()
                .select(
                        "brand_company_name AS advertiser",
                        "SUM(jj_cash_amount) AS consume"
                )
                .from("xhs_target_detail")
                .where("date_key BETWEEN ? AND ?", start, end)
                .groupBy("brand_company_name");

        List<Map> rows = this.getMapper().selectListByQueryAs(qw, Map.class);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }

        // 2️⃣ 层级阈值
        BigDecimal L1 = new BigDecimal("180000");
        BigDecimal L2 = new BigDecimal("600000");

        int cntLt18 = 0;
        int cnt18to60 = 0;
        int cntGt60 = 0;

        for (Map row : rows) {
            BigDecimal consume = safe((BigDecimal) row.get("consume"));

            if (consume.compareTo(L1) < 0) {
                cntLt18++;
            } else if (consume.compareTo(L2) <= 0) {
                cnt18to60++;
            } else {
                cntGt60++;
            }
        }

        // 3️⃣ 返回主体数量
        List<Map<String, Object>> result = new ArrayList<>();
        if (cntLt18 > 0) {
            result.add(mapItem("18w以下", BigDecimal.valueOf(cntLt18)));
        }
        if (cnt18to60 > 0) {
            result.add(mapItem("18w-60w", BigDecimal.valueOf(cnt18to60)));
        }
        if (cntGt60 > 0) {
            result.add(mapItem("60w以上", BigDecimal.valueOf(cntGt60)));
        }

        return result;
    }


    private Map<String, Object> mapItem(String name, BigDecimal value) {
        Map<String, Object> m = new HashMap<>();
        m.put("name", name);
        m.put("value", value);
        return m;
    }

    /**
     * 类型占比（新客 / 流转 / 存量）
     * 优先级：新客 > 流转 > 存量
     */
    private List<Map<String, Object>> aggregateTypeStructure(
            LocalDate start,
            LocalDate end
    ) {

        // 1️⃣ 当前双月字符串（用于连表）
        String cycle = calcBimonthPeriod(start);

        // 2️⃣ 加载判定数据（复用你之前的逻辑）
        Set<String> newOpenSet = loadNewOpenSet(cycle);
        Map<String, Boolean> flowMap = loadFlowMap(cycle);

        // 3️⃣ 按广告主聚合双月消耗
        QueryWrapper qw = QueryWrapper.create()
                .select(
                        "brand_company_name AS advertiser",
                        "SUM(jj_cash_amount) AS consume"
                )
                .from("xhs_target_detail")
                .where("date_key BETWEEN ? AND ?", start, end)
                .groupBy("brand_company_name");

        List<Map> rows =
                this.getMapper().selectListByQueryAs(qw, Map.class);

        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }

        BigDecimal newSum = BigDecimal.ZERO;
        BigDecimal flowSum = BigDecimal.ZERO;
        BigDecimal stockSum = BigDecimal.ZERO;

        // 4️⃣ 按优先级归类
        for (Map row : rows) {

            String advertiser = ((String) row.get("advertiser")).trim();
            BigDecimal consume = safe((BigDecimal) row.get("consume"));

            if (newOpenSet.contains(advertiser)) {
                newSum = newSum.add(consume);
            } else if (flowMap.getOrDefault(advertiser, false)) {
                flowSum = flowSum.add(consume);
            } else {
                stockSum = stockSum.add(consume);
            }
        }

        // 5️⃣ 组装饼图结构
        List<Map<String, Object>> result = new ArrayList<>();
        result.add(mapItem("新客", newSum));
        result.add(mapItem("流转", flowSum));
        result.add(mapItem("存量", stockSum));

        // 过滤 0 值
        result.removeIf(m ->
                safe((BigDecimal) m.get("value"))
                        .compareTo(BigDecimal.ZERO) <= 0
        );

        return result;
    }

    /**
     * 类型占比（广告主数）
     * 规则：新客 > 流转 > 存量
     * value = 广告主数量
     */
    private List<Map<String, Object>> aggregateTypeCountStructure(
            LocalDate start,
            LocalDate end
    ) {

        String cycle = calcBimonthPeriod(start);

        Set<String> newOpenSet = loadNewOpenSet(cycle);
        Map<String, Boolean> flowMap = loadFlowMap(cycle);

        QueryWrapper qw = QueryWrapper.create()
                .select("brand_company_name AS advertiser")
                .from("xhs_target_detail")
                .where("date_key BETWEEN ? AND ?", start, end)
                .groupBy("brand_company_name");

        List<Map> rows = this.getMapper().selectListByQueryAs(qw, Map.class);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }

        int newCnt = 0;
        int flowCnt = 0;
        int stockCnt = 0;

        for (Map row : rows) {
            String advertiser = ((String) row.get("advertiser")).trim();

            if (newOpenSet.contains(advertiser)) {
                newCnt++;
            } else if (flowMap.getOrDefault(advertiser, false)) {
                flowCnt++;
            } else {
                stockCnt++;
            }
        }

        List<Map<String, Object>> result = new ArrayList<>();
        if (newCnt > 0) result.add(mapItem("新客", BigDecimal.valueOf(newCnt)));
        if (flowCnt > 0) result.add(mapItem("流转", BigDecimal.valueOf(flowCnt)));
        if (stockCnt > 0) result.add(mapItem("存量", BigDecimal.valueOf(stockCnt)));

        return result;
    }

    /**
     * 自运营占比（广告主数）
     */
    private List<Map<String, Object>> aggregateSelfCountStructure(
            LocalDate start,
            LocalDate end
    ) {

        List<NowDoubleSelfEntity> rules = nowDoubleSelfService.list();
        if (rules == null || rules.isEmpty()) {
            return Collections.emptyList();
        }

        QueryWrapper qw = QueryWrapper.create()
                .select(
                        "date_key",
                        "brand_company_name",
                        "virtual_seller_id",
                        "platform"
                )
                .from("xhs_target_detail")
                .where("date_key BETWEEN ? AND ?", start, end);

        List<Map> rows = this.getMapper().selectListByQueryAs(qw, Map.class);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }

        Set<String> selfSet = new HashSet<>();
        Set<String> otherSet = new HashSet<>();

        for (Map row : rows) {

            String advertiser = (String) row.get("brand_company_name");
            if (advertiser == null) continue;

            LocalDate date = ((java.sql.Date) row.get("date_key")).toLocalDate();
            String sub = (String) row.get("virtual_seller_id");
            String platform = (String) row.get("platform");

            boolean isSelf = false;

            for (NowDoubleSelfEntity r : rules) {
                if (!Objects.equals(r.getSubAccountId(), sub)) continue;
                if (!Objects.equals(r.getPlatform(), platform)) continue;

                String[] parts = r.getOperateTime().split(" 至 ");
                LocalDate s = LocalDate.parse(parts[0]);
                LocalDate e = LocalDate.parse(parts[1]);

                if (!date.isBefore(s) && !date.isAfter(e)
                        && "自运营".equals(r.getTag())) {
                    isSelf = true;
                    break;
                }
            }

            if (isSelf) selfSet.add(advertiser.trim());
            else otherSet.add(advertiser.trim());
        }

        List<Map<String, Object>> result = new ArrayList<>();
        if (!selfSet.isEmpty())
            result.add(mapItem("自运营", BigDecimal.valueOf(selfSet.size())));
        if (!otherSet.isEmpty())
            result.add(mapItem("非自运营", BigDecimal.valueOf(otherSet.size())));

        return result;
    }


    /**
     * 加载：自运营广告主 → 双月消耗金额 Map
     * key = advertiser
     * value = 自运营双月总消耗
     */
    private Map<String, BigDecimal> loadSelfAdvertiserConsumeMap(
            LocalDate start,
            LocalDate end
    ) {

        List<NowDoubleSelfEntity> ruleEntities = nowDoubleSelfService.list();
        if (ruleEntities == null || ruleEntities.isEmpty()) {
            return Collections.emptyMap();
        }

        class SelfRule {
            String subAccountId;
            String platform;
            LocalDate startDate;
            LocalDate endDate;
            String tag;
        }

        List<SelfRule> rules = new ArrayList<>();
        for (NowDoubleSelfEntity e : ruleEntities) {
            if (e.getSubAccountId() == null
                    || e.getPlatform() == null
                    || e.getOperateTime() == null
                    || e.getTag() == null) {
                continue;
            }

            String[] parts = e.getOperateTime().split(" 至 ");
            if (parts.length != 2) continue;

            SelfRule r = new SelfRule();
            r.subAccountId = e.getSubAccountId().trim();
            r.platform = e.getPlatform().trim();
            r.startDate = LocalDate.parse(parts[0].trim());
            r.endDate = LocalDate.parse(parts[1].trim());
            r.tag = e.getTag().trim();

            rules.add(r);
        }

        if (rules.isEmpty()) {
            return Collections.emptyMap();
        }

        QueryWrapper qw = QueryWrapper.create()
                .select(
                        "date_key",
                        "brand_company_name",
                        "virtual_seller_id",
                        "platform",
                        "jj_cash_amount"
                )
                .from("xhs_target_detail")
                .where("date_key BETWEEN ? AND ?", start, end);

        List<Map> rows = this.getMapper().selectListByQueryAs(qw, Map.class);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyMap();
        }

        Map<String, BigDecimal> result = new HashMap<>();

        for (Map row : rows) {

            LocalDate date =
                    ((java.sql.Date) row.get("date_key")).toLocalDate();

            String advertiser = (String) row.get("brand_company_name");
            String sub = (String) row.get("virtual_seller_id");
            String platform = (String) row.get("platform");
            BigDecimal consume = safe((BigDecimal) row.get("jj_cash_amount"));

            if (advertiser == null || sub == null || platform == null) continue;

            boolean isSelf = false;

            for (SelfRule rule : rules) {
                if (!rule.subAccountId.equals(sub.trim())) continue;
                if (!rule.platform.equals(platform.trim())) continue;

                if (!date.isBefore(rule.startDate) && !date.isAfter(rule.endDate)
                        && "自运营".equals(rule.tag)) {
                    isSelf = true;
                    break;
                }
            }

            if (isSelf) {
                result.put(
                        advertiser.trim(),
                        result.getOrDefault(advertiser.trim(), BigDecimal.ZERO)
                                .add(consume)
                );
            }
        }

        return result;
    }


    private Map<String, Boolean> loadFlowMap(String cycle) {

        List<FlowCustomerEntity> list =
                flowCustomerService.list();

        Map<String, Boolean> map = new HashMap<>();

        for (FlowCustomerEntity fc : list) {

            if (fc.getCustomerGroup() == null
                    || fc.getCycle() == null) {
                continue;
            }

            String normalized = normalizeBimonth(fc.getCycle());
            if (!cycle.equals(normalized)) {
                continue;
            }

            // ⭐ 只收集“可剔除”的流转客户
            if (fc.getIsFlowCustomer() == 1
                    && fc.getIsIncluded() != 1) {

                map.put(fc.getCustomerGroup().trim(), true);
            }
        }

        return map;
    }


    private Set<String> loadNewOpenSet(String cycle) {

        List<NewOpenEntity> list =
                newOpenService.list();

        Set<String> result = new HashSet<>();
        String nextCycle = getNextCycle(cycle);

        for (NewOpenEntity ne : list) {
            if (ne.getCompanyName() == null || ne.getCycle() == null) continue;

            String normalized = normalizeBimonth(ne.getCycle());
            if (cycle.equals(normalized) || nextCycle.equals(normalized)) {
                result.add(ne.getCompanyName());
            }
        }
        return result;
    }

    private String getNextCycle(String cycle) {
        String[] parts = cycle
                .replace("年", "-")
                .replace("月", "")
                .split("-");

        int year = Integer.parseInt(parts[0]);
        int start = Integer.parseInt(parts[1]) + 2;
        if (start > 12) {
            start -= 12;
            year++;
        }
        // ⚠️ 你原来这里格式有点不统一，但不影响你 normalize 逻辑
        return String.format("%d年%02d-%02d月", year, start, start + 1);
    }

    /**
     * 自运营消耗层级占比（严格按 operate_time 生效区间判定）
     * 逻辑完全等价于：
     *
     *   t.virtual_seller_id = s.sub_account_id
     *   AND t.platform = s.platform
     *   AND t.date_key BETWEEN operate_start AND operate_end
     *
     * 只统计【命中自运营规则】的消耗，再按 18w / 60w 分桶
     */
    /**
     * 自运营消耗层级占比
     * 口径：
     * 1️⃣ 行级判定是否命中【自运营规则】
     * 2️⃣ 按 brand_company_name 聚合自运营双月消耗
     * 3️⃣ 按 18w / 60w 分桶统计金额占比
     */
    private List<Map<String, Object>> aggregateSelfLevelStructure(
            LocalDate start,
            LocalDate end
    ) {

        // ================= 1️⃣ 加载自运营规则 =================
        List<NowDoubleSelfEntity> ruleEntities = nowDoubleSelfService.list();
        if (ruleEntities == null || ruleEntities.isEmpty()) {
            return Collections.emptyList();
        }

        class SelfRule {
            String subAccountId;
            String platform;
            LocalDate startDate;
            LocalDate endDate;
            String tag;
        }

        List<SelfRule> rules = new ArrayList<>();

        for (NowDoubleSelfEntity e : ruleEntities) {
            if (e.getSubAccountId() == null
                    || e.getPlatform() == null
                    || e.getOperateTime() == null
                    || e.getTag() == null) {
                continue;
            }

            String[] parts = e.getOperateTime().split(" 至 ");
            if (parts.length != 2) continue;

            SelfRule r = new SelfRule();
            r.subAccountId = e.getSubAccountId().trim();
            r.platform = e.getPlatform().trim();
            r.startDate = LocalDate.parse(parts[0].trim());
            r.endDate = LocalDate.parse(parts[1].trim());
            r.tag = e.getTag().trim();

            rules.add(r);
        }

        if (rules.isEmpty()) {
            return Collections.emptyList();
        }

        // ================= 2️⃣ 拉取事实行级消耗（带广告主） =================
        QueryWrapper qw = QueryWrapper.create()
                .select(
                        "date_key",
                        "brand_company_name",
                        "virtual_seller_id",
                        "platform",
                        "jj_cash_amount"
                )
                .from("xhs_target_detail")
                .where("date_key BETWEEN ? AND ?", start, end);

        List<Map> rows = this.getMapper().selectListByQueryAs(qw, Map.class);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }

        // ================= 3️⃣ 按广告主聚合自运营消耗 =================
        Map<String, BigDecimal> advertiserConsumeMap = new HashMap<>();

        for (Map row : rows) {

            LocalDate date =
                    ((java.sql.Date) row.get("date_key")).toLocalDate();

            String advertiser = (String) row.get("brand_company_name");
            String subAccountId = (String) row.get("virtual_seller_id");
            String platform = (String) row.get("platform");
            BigDecimal consume = safe((BigDecimal) row.get("jj_cash_amount"));

            if (advertiser == null || subAccountId == null || platform == null) {
                continue;
            }

            boolean isSelf = false;

            for (SelfRule rule : rules) {

                if (!rule.subAccountId.equals(subAccountId.trim())) continue;
                if (!rule.platform.equals(platform.trim())) continue;

                // 等价 SQL BETWEEN
                if (!date.isBefore(rule.startDate) && !date.isAfter(rule.endDate)) {
                    if ("自运营".equals(rule.tag)) {
                        isSelf = true;
                    }
                    break;
                }
            }

            if (isSelf) {
                advertiserConsumeMap.put(
                        advertiser.trim(),
                        advertiserConsumeMap
                                .getOrDefault(advertiser.trim(), BigDecimal.ZERO)
                                .add(consume)
                );
            }
        }

        if (advertiserConsumeMap.isEmpty()) {
            return Collections.emptyList();
        }

        // ================= 4️⃣ 按层级分桶（按广告主） =================
        BigDecimal L1 = new BigDecimal("180000");
        BigDecimal L2 = new BigDecimal("600000");

        BigDecimal sumLt18 = BigDecimal.ZERO;
        BigDecimal sum18to60 = BigDecimal.ZERO;
        BigDecimal sumGt60 = BigDecimal.ZERO;

        for (BigDecimal total : advertiserConsumeMap.values()) {

            if (total.compareTo(L1) < 0) {
                sumLt18 = sumLt18.add(total);
            } else if (total.compareTo(L2) <= 0) {
                sum18to60 = sum18to60.add(total);
            } else {
                sumGt60 = sumGt60.add(total);
            }
        }

        // ================= 5️⃣ 返回饼图结构 =================
        List<Map<String, Object>> result = new ArrayList<>();

        if (sumLt18.compareTo(BigDecimal.ZERO) > 0) {
            result.add(mapItem("18w以下", sumLt18));
        }
        if (sum18to60.compareTo(BigDecimal.ZERO) > 0) {
            result.add(mapItem("18w-60w", sum18to60));
        }
        if (sumGt60.compareTo(BigDecimal.ZERO) > 0) {
            result.add(mapItem("60w以上", sumGt60));
        }

        return result;
    }


    /**
     * 自运营消耗层级（广告主数）
     */
    private List<Map<String, Object>> aggregateSelfLevelCountStructure(
            LocalDate start,
            LocalDate end
    ) {

        // 复用你现有 amount 版的前半段逻辑
        Map<String, BigDecimal> advertiserConsumeMap =
                loadSelfAdvertiserConsumeMap(start, end);

        if (advertiserConsumeMap.isEmpty()) {
            return Collections.emptyList();
        }

        BigDecimal L1 = new BigDecimal("180000");
        BigDecimal L2 = new BigDecimal("600000");

        int cntLt18 = 0;
        int cnt18to60 = 0;
        int cntGt60 = 0;

        for (BigDecimal total : advertiserConsumeMap.values()) {
            if (total.compareTo(L1) < 0) cntLt18++;
            else if (total.compareTo(L2) <= 0) cnt18to60++;
            else cntGt60++;
        }

        List<Map<String, Object>> result = new ArrayList<>();
        if (cntLt18 > 0) result.add(mapItem("18w以下", BigDecimal.valueOf(cntLt18)));
        if (cnt18to60 > 0) result.add(mapItem("18w-60w", BigDecimal.valueOf(cnt18to60)));
        if (cntGt60 > 0) result.add(mapItem("60w以上", BigDecimal.valueOf(cntGt60)));

        return result;
    }


    /**
     * 层级占比（按广告主双月【消耗金额】）
     * value = 金额
     */
    private List<Map<String, Object>> aggregateLevelAmountStructure(
            LocalDate start,
            LocalDate end
    ) {
        QueryWrapper qw = QueryWrapper.create()
                .select(
                        "brand_company_name AS advertiser",
                        "SUM(jj_cash_amount) AS consume"
                )
                .from("xhs_target_detail")
                .where("date_key BETWEEN ? AND ?", start, end)
                .groupBy("brand_company_name");

        List<Map> rows = this.getMapper().selectListByQueryAs(qw, Map.class);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }

        BigDecimal L1 = new BigDecimal("180000");
        BigDecimal L2 = new BigDecimal("600000");

        BigDecimal sumLt18 = BigDecimal.ZERO;
        BigDecimal sum18to60 = BigDecimal.ZERO;
        BigDecimal sumGt60 = BigDecimal.ZERO;

        for (Map row : rows) {
            BigDecimal consume = safe((BigDecimal) row.get("consume"));

            if (consume.compareTo(L1) < 0) {
                sumLt18 = sumLt18.add(consume);
            } else if (consume.compareTo(L2) <= 0) {
                sum18to60 = sum18to60.add(consume);
            } else {
                sumGt60 = sumGt60.add(consume);
            }
        }

        List<Map<String, Object>> result = new ArrayList<>();
        if (sumLt18.compareTo(BigDecimal.ZERO) > 0) {
            result.add(mapItem("18w以下", sumLt18));
        }
        if (sum18to60.compareTo(BigDecimal.ZERO) > 0) {
            result.add(mapItem("18w-60w", sum18to60));
        }
        if (sumGt60.compareTo(BigDecimal.ZERO) > 0) {
            result.add(mapItem("60w以上", sumGt60));
        }

        return result;
    }



    private String resolveLevel(BigDecimal consume) {
        if (consume.compareTo(new BigDecimal("180000")) < 0) {
            return "18w以下";
        }
        if (consume.compareTo(new BigDecimal("600000")) <= 0) {
            return "18w-60w";
        }
        return "60w以上";
    }

    private BigDecimal resolveLevelTarget(String level) {
        switch (level) {
            case "18w-60w":
                return new BigDecimal("180000");
            case "60w以上":
                return new BigDecimal("600000");
            default:
                return BigDecimal.ZERO;
        }
    }


}
