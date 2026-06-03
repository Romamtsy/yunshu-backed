package com.cool.modules.tiktok.service.impl;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseServiceImpl;

// 🔴 1. 移除了 AccountMonitorEntity 的导入，替换为 ArkCost 的导入
import com.cool.modules.tiktok.entity.ArkCostEntity;
import com.cool.modules.tiktok.service.ArkCostService;

import com.cool.modules.metadata.entity.MetadataInfoEntity;
import com.cool.modules.metadata.service.MetadataInfoService;
import com.cool.modules.policy.entity.PolQuWeiEntity;
import com.cool.modules.policy.entity.PolicyEntity;
import com.cool.modules.policy.entity.util.Rebate;
import com.cool.modules.policy.service.PolQuWeiService;
import com.cool.modules.policy.service.PolicyService;
import com.cool.modules.tiktok.entity.BasicDataEntity;
import com.cool.modules.tiktok.entity.BiddingCategoryEntity;
import com.cool.modules.tiktok.entity.PredictionSpillEntity;
import com.cool.modules.tiktok.mapper.BasicDataMapper;
import com.cool.modules.tiktok.service.BasicDataService;
import com.cool.modules.tiktok.service.BiddingCategoryService;
import com.cool.modules.tiktok.service.PredictionSpillService;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.WeekFields;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class BasicDataServiceImpl
        extends BaseServiceImpl<BasicDataMapper, BasicDataEntity>
        implements BasicDataService {

    // 🔴 2. 注入巨量方舟的服务，抛弃 AccountMonitorService
    @Autowired
    private ArkCostService arkCostService;

    @Autowired
    private MetadataInfoService metadataInfoService;

    @Autowired
    private PredictionSpillService predictionSpillService;

    @Autowired
    private PolicyService policyService;

    @Autowired
    private PolQuWeiService polQuWeiService;

    @Autowired
    private BiddingCategoryService biddingCategoryService;

    private static final Set<String> SPECIAL_ROUTE_A_CUSTOMERS = Set.of(
            "北京佳时特装饰工程有限公司",
            "北京巧创空间装饰设计有限公司"
    );

    // =========================================================
    // =                  底层构建（完全切换至 ArkCost）           =
    // =========================================================

    private String toPolicyAccountType(String dataType) {
        if (dataType == null) return null;
        switch (dataType.toUpperCase()) {
            case "QIANCHUAN": return "千川";
            case "LOCAL": return "本地推";
            default: return dataType;
        }
    }

    @Override
    public void buildBaseData() {
        // 全量构建：改为从巨量方舟表中拉取全部数据
        List<ArkCostEntity> arks = arkCostService.list();
        if (arks == null || arks.isEmpty()) return;

        List<BasicDataEntity> batch = new ArrayList<>();

        // 预加载趣为客户匹配集
        Set<String> quWeiKeys = new HashSet<>();
        List<PolQuWeiEntity> quWeiList = polQuWeiService.list();
        if (quWeiList != null) {
            for (PolQuWeiEntity qw : quWeiList) {
                String name = qw.getAdvertiserName() == null ? "" : qw.getAdvertiserName().trim();
                String type = qw.getAccountType() == null ? "" : qw.getAccountType().trim();
                quWeiKeys.add(name + "|" + type);
            }
        }

        for (ArkCostEntity ark : arks) {
            if (StrUtil.isBlank(ark.getAdvertiserId())) continue;

            // 🔴 修复点：将 String 类型的广告主ID转为 Long，直接作为主键去查 metadata_info
            Long advId;
            try {
                advId = Long.parseLong(ark.getAdvertiserId());
            } catch (Exception ex) {
                continue; // 转换失败说明ID不合法，跳过
            }

            MetadataInfoEntity mi = metadataInfoService.getById(advId);
            if (mi == null) continue;

            BasicDataEntity data = buildOne(ark, mi, quWeiKeys);
            if (data != null) batch.add(data);
        }

        this.remove(QueryWrapper.create().from(BasicDataEntity.class).where("1 = 1"));
        this.saveBatch(batch, 500);
    }

    @Override
    public void updateDailyBaseData() {
        LocalDate yesterday = LocalDate.now().minusDays(1);
        String dateStr = yesterday.toString();

        // 每日更新：改为从巨量方舟表中拉取昨日数据
        List<ArkCostEntity> arks = arkCostService.list(
                QueryWrapper.create().eq("p_date", dateStr)
        );

        if (arks == null || arks.isEmpty()) return;

        List<BasicDataEntity> batch = new ArrayList<>();

        // 预加载趣为客户匹配集
        Set<String> quWeiKeys = new HashSet<>();
        List<PolQuWeiEntity> quWeiList = polQuWeiService.list();
        if (quWeiList != null) {
            for (PolQuWeiEntity qw : quWeiList) {
                String name = qw.getAdvertiserName() == null ? "" : qw.getAdvertiserName().trim();
                String type = qw.getAccountType() == null ? "" : qw.getAccountType().trim();
                quWeiKeys.add(name + "|" + type);
            }
        }

        for (ArkCostEntity ark : arks) {
            if (StrUtil.isBlank(ark.getAdvertiserId())) continue;

            // 🔴 修复点：同样改用 getById
            Long advId;
            try {
                advId = Long.parseLong(ark.getAdvertiserId());
            } catch (Exception ex) {
                continue;
            }

            MetadataInfoEntity mi = metadataInfoService.getById(advId);
            if (mi == null) continue;

            BasicDataEntity e = buildOne(ark, mi, quWeiKeys);
            if (e == null) continue;
            e.setReportDate(yesterday);
            batch.add(e);
        }

        if (batch.isEmpty()) return;
        this.remove(QueryWrapper.create().eq("report_date", yesterday));
        this.saveBatch(batch, 500);
    }

    // 🔴 核心组装逻辑：入参换为 ArkCostEntity
    private BasicDataEntity buildOne(ArkCostEntity ark, MetadataInfoEntity mi1, Set<String> quWeiKeys) {
        Long accountId = mi1.getId();
        Long parentId = mi1.getParentId();

        MetadataInfoEntity mi2 = null;
        if (parentId != null) mi2 = metadataInfoService.getById(parentId);
        MetadataInfoEntity meta = (mi2 != null ? mi2 : mi1);

        JSONObject parentAttrs = meta.getAttributes() == null ? new JSONObject() : meta.getAttributes();
//        Integer isBrand = parentAttrs.getInteger("is_brand");
//        if (isBrand != null && isBrand == 1) return null;

        JSONObject childAttrs = mi1.getAttributes() == null ? new JSONObject() : mi1.getAttributes();
        String accountName = childAttrs.getString("account_name");
        String dataType = mi1.getDataType();
        // ark 优先, metadata_info 兜底
        String customerName = ark.getCustomerName();
        if (customerName == null || customerName.isBlank()) {
            customerName = parentAttrs.getString("advertiser_name");
        }
        String rechargeMethod = parentAttrs.getString("pay_methods");

        BasicDataEntity e = new BasicDataEntity();

        // 🔴 1. 巨量方舟的日期是 String，转为 LocalDate
        LocalDate d = LocalDate.parse(ark.getPDate());

        // 🔴 2. 消耗金额转换
        Double totalCostVal = ark.getTotalCost() == null ? 0.0 : ark.getTotalCost();
        BigDecimal cost = BigDecimal.valueOf(totalCostVal);

        e.setReportDate(d);
        e.setYear(d.getYear());
        e.setMonth(d.getMonthValue());
        e.setQuarter((d.getMonthValue() + 2) / 3);
        e.setWeekOfYear(d.get(WeekFields.ISO.weekOfYear()));
        e.setCustomerName(customerName);
        e.setAccountName(accountName);
        e.setAccountId(accountId); // 从内部元数据里拿出的 ID
        e.setParentId(parentId);

        // 广告主 ID (处理 String 转 Long)
        try {
            e.setAdvertiserId(Long.parseLong(ark.getAdvertiserId()));
        } catch (Exception ex) {
            e.setAdvertiserId(null);
        }

        // ark 优先, metadata 兜底
        String accountTypeCn = ark.getAccountType();
        if (accountTypeCn == null || accountTypeCn.isBlank()) {
            accountTypeCn = toPolicyAccountType(dataType);
        }
        e.setAccountType(accountTypeCn);

        // 通过 qw_wei_policy 匹配判定所属公司
        String companyBelong;
        String quWeiKey = (customerName == null ? "" : customerName.trim())
                + "|" + (accountTypeCn == null ? "" : accountTypeCn.trim());
        if (quWeiKeys.contains(quWeiKey)) {
            companyBelong = "趣为";
        } else {
            companyBelong = "好玩";
        }
        e.setCompanyBelong(companyBelong);

        // 🔴 3. 行业转换
        e.setFirstClass(ark.getFirstIndustry());
        e.setSecondClass(ark.getSecondIndustry());

        // 🔴 4. 标签解析转换 (系统标签、预结算标签、报备标签 的映射)
        e.setTag(resolveTag(ark.getPreSettlementTag(), ark.getSystemTag(), ark.getReportTag()));

        // 竞价类别
        e.setBiddingCategory(resolveBiddingCategory(ark, accountTypeCn, parentAttrs));
        e.setCost(cost);

        // --- ⬇️ 下面的返点、利润计算逻辑完全无需改动 ---
        BigDecimal policyRate = findPolicyRate(accountTypeCn, e.getBiddingCategory(), e.getTag());
        e.setPolicyRate(policyRate);
        BigDecimal estimatedRebate = cost.multiply(policyRate);
        e.setEstimatedRebate(estimatedRebate);

        BigDecimal actualRate = findActualRate(e.getAdvertiserId(), accountTypeCn, d, customerName, companyBelong);
        actualRate = adjustRecharge(actualRate, rechargeMethod);
        e.setActualRebateRate(actualRate);

        BigDecimal actualAmount;
        BigDecimal rate = actualRate == null ? BigDecimal.ZERO : actualRate;
        if (rate.compareTo(BigDecimal.ONE) == 0 || rate.compareTo(BigDecimal.valueOf(0.98)) == 0) {
            actualAmount = estimatedRebate;
        } else {
            BigDecimal divisor = BigDecimal.ONE.add(rate);
            if (divisor.compareTo(BigDecimal.ZERO) == 0) actualAmount = BigDecimal.ZERO;
            else actualAmount = cost.divide(divisor, 6, RoundingMode.HALF_UP).multiply(rate).setScale(2, RoundingMode.HALF_UP);
        }

        e.setActualRebateAmount(actualAmount);
        e.setEstimatedProfit(estimatedRebate.subtract(actualAmount));

        return e;
    }

    private String resolveTag(String pre, String sys, String rep) {
        return pick(pre, pick(sys, pick(rep, "未知")));
    }

    private String pick(String a, String b) {
        if (a == null) return b;
        String s = a.trim();
        if (s.isEmpty() || "(null)".equals(s) || "--".equals(s)) return b;
        return a;
    }

    // 🔴 竞价类别解析入参换为 ArkCostEntity
    private String resolveBiddingCategory(ArkCostEntity ark, String accountTypeCn, JSONObject parentAttrs) {
        if ("千川".equals(accountTypeCn)) {
            String isQc = parentAttrs.getString("is_qianchuan");
            return "是".equals(isQc) ? "品牌库" : "非品牌库";
        }
        if (ark.getFirstIndustry() == null && ark.getSecondIndustry() == null) return "未知";
        BiddingCategoryEntity bc = biddingCategoryService.getOne(
                QueryWrapper.create().eq("first", ark.getFirstIndustry()).eq("second", ark.getSecondIndustry())
        );
        return (bc != null && bc.getTag() != null && !bc.getTag().isBlank()) ? bc.getTag() : "未知";
    }

    private BigDecimal findPolicyRate(String accountTypeCn, String biddingCategory, String tag) {
        PredictionSpillEntity row = predictionSpillService.getOne(
                new QueryWrapper().eq("business", accountTypeCn).eq("biddingcategory", biddingCategory).eq("operationalstrategy", tag)
        );
        return (row != null && row.getPolicypoints() != null) ? BigDecimal.valueOf(row.getPolicypoints()) : BigDecimal.ZERO;
    }

    private BigDecimal findActualRate(Long advertiserId, String accountTypeCn, LocalDate d, String customer, String companyBelong) {
        if (advertiserId == null || accountTypeCn == null || d == null) return BigDecimal.ZERO;
        List<Rebate> list = resolvePolicyRebateList(advertiserId, accountTypeCn, customer, companyBelong);
        return matchRebate(list, d);
    }

    private List<Rebate> resolvePolicyRebateList(Long advertiserId, String accountTypeCn, String customer, String companyBelong) {
        boolean useRouteA = SPECIAL_ROUTE_A_CUSTOMERS.contains(customer);
        String belong = companyBelong == null ? "" : companyBelong.trim();
        String normalizedCustomer = customer == null ? "" : customer.trim();

        if ("趣为".equals(belong)) {
            if (normalizedCustomer.isBlank() || accountTypeCn == null || accountTypeCn.isBlank()) return Collections.emptyList();
            PolQuWeiEntity p = polQuWeiService.getOne(
                    QueryWrapper.create().eq("advertiser_name", normalizedCustomer).eq("account_type", accountTypeCn)
            );
            if (p == null) return Collections.emptyList();
            return useRouteA ? safeRebateList(p.getNowRebateA()) : safeRebateList(p.getNowRebate());
        }

        if (advertiserId == null) return Collections.emptyList();
        PolicyEntity p = policyService.getOne(
                QueryWrapper.create().eq("advertiser_id", advertiserId).eq("account_type", accountTypeCn)
        );
        if (p == null) return Collections.emptyList();
        return useRouteA ? safeRebateList(p.getNowRebateA()) : safeRebateList(p.getNowRebate());
    }

    private List<Rebate> safeRebateList(List<Rebate> list) {
        return list == null ? Collections.emptyList() : list;
    }

    private BigDecimal matchRebate(List<Rebate> list, LocalDate d) {
        if (list == null || list.isEmpty()) return BigDecimal.ZERO;
        for (Rebate r : list) {
            if (r == null || r.getStartDate() == null || r.getEndDate() == null) continue;
            if (!d.isBefore(r.getStartDate()) && !d.isAfter(r.getEndDate())) {
                return r.getRebateNum() == null ? BigDecimal.ZERO : BigDecimal.valueOf(r.getRebateNum());
            }
        }
        return BigDecimal.ZERO;
    }

    private BigDecimal adjustRecharge(BigDecimal rate, String method) {
        if (rate == null) rate = BigDecimal.ZERO;
        if (method != null && (method.contains("二代") || method.contains("对私"))) {
            rate = rate.subtract(BigDecimal.valueOf(0.02));
            if (rate.compareTo(BigDecimal.ZERO) < 0) rate = BigDecimal.ZERO;
        }
        return rate;
    }

    // =========================================================
    // =               看  板  统  计  接  口                    =
    // =========================================================

    @Override
    public Map<String, List<Map<String, Object>>> getPlatformMoney() {
        Map<String, List<Map<String, Object>>> result = new LinkedHashMap<>();

        // 查出全量 2026 年数据
        List<BasicDataEntity> list2026 = this.list(QueryWrapper.create().eq("year", 2026));

        String[] companies = {"好玩", "趣为"};
        String[] platforms = {"AD", "本地推", "千川"};

        for (String company : companies) {
            Map<String, BigDecimal> moneyMap = new HashMap<>();
            Map<String, BigDecimal> spitMap = new HashMap<>();

            for (BasicDataEntity e : list2026) {
                String actualCompany = "趣为".equals(e.getCompanyBelong()) ? "趣为" : "好玩";
                if (!actualCompany.equals(company)) continue;

                String type = e.getAccountType();
                if (type == null) continue;

                BigDecimal money = Optional.ofNullable(e.getEstimatedRebate()).orElse(BigDecimal.ZERO);
                BigDecimal spit = Optional.ofNullable(e.getActualRebateAmount()).orElse(BigDecimal.ZERO);

                moneyMap.put(type, moneyMap.getOrDefault(type, BigDecimal.ZERO).add(money));
                spitMap.put(type, spitMap.getOrDefault(type, BigDecimal.ZERO).add(spit));
            }

            List<Map<String, Object>> companyList = new ArrayList<>();
            for (String p : platforms) {
                BigDecimal m = moneyMap.getOrDefault(p, BigDecimal.ZERO);
                BigDecimal s = spitMap.getOrDefault(p, BigDecimal.ZERO);
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("platform", p);
                map.put("money", m);
                map.put("spit", s);
                map.put("difference", m.subtract(s));
                companyList.add(map);
            }
            result.put(company, companyList);
        }

        return result;
    }

    @Override
    public Map<String, Object> getWeeklyStats(String companyBelong) {
        Map<String, Object> result = new LinkedHashMap<>();

        LocalDate dataDate = LocalDate.now().minusDays(1);
        int dow = dataDate.getDayOfWeek().getValue();

        LocalDate currentWeekStart = dataDate.minusDays(dow - 1);
        LocalDate currentWeekEnd = dataDate;
        LocalDate lastWeekStart = currentWeekStart.minusWeeks(1);
        LocalDate lastWeekEnd = currentWeekStart.minusDays(1);

        QueryWrapper currentQw = QueryWrapper.create().ge("report_date", currentWeekStart).le("report_date", currentWeekEnd);
        QueryWrapper lastQw = QueryWrapper.create().ge("report_date", lastWeekStart).le("report_date", lastWeekEnd);

        if (StrUtil.isNotBlank(companyBelong)) {
            currentQw.eq("company_belong", companyBelong);
            lastQw.eq("company_belong", companyBelong);
        }

        List<BasicDataEntity> thisWeekData = this.list(currentQw);
        List<BasicDataEntity> lastWeekData = this.list(lastQw);

        Map<String, BigDecimal> thisWeekMap = sumByType(thisWeekData);
        Map<String, BigDecimal> lastWeekMap = sumByType(lastWeekData);

        String[] platforms = {"AD", "本地推", "千川"};
        for (String type : platforms) {
            BigDecimal current = thisWeekMap.getOrDefault(type, BigDecimal.ZERO);
            BigDecimal last = lastWeekMap.getOrDefault(type, BigDecimal.ZERO);

            BigDecimal change = BigDecimal.ZERO;
            if (last.compareTo(BigDecimal.ZERO) > 0) {
                change = current.subtract(last).divide(last, 4, RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(100));
            }

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("current", current);
            item.put("last", last);
            item.put("change", change);
            result.put(type, item);
        }
        return result;
    }

    @Override
    public Map<String, Object> getWeeklyTrend(String companyBelong) {
        Map<String, Object> result = new LinkedHashMap<>();

        LocalDate dataDate = LocalDate.now().minusDays(1);
        int dow = dataDate.getDayOfWeek().getValue();
        LocalDate weekStart = dataDate.minusDays(dow - 1);
        LocalDate weekEnd = dataDate;

        QueryWrapper qw = QueryWrapper.create().ge("report_date", weekStart).le("report_date", weekEnd);
        if (StrUtil.isNotBlank(companyBelong)) {
            qw.eq("company_belong", companyBelong);
        }

        List<BasicDataEntity> records = this.list(qw);

        if (records == null || records.isEmpty()) {
            result.put("xAxis", Collections.emptyList());
            result.put("series", Collections.emptyMap());
            result.put("dates", Collections.emptyList());
            return result;
        }

        List<LocalDate> dateList = new ArrayList<>();
        LocalDate cursor = weekStart;
        while (!cursor.isAfter(weekEnd)) {
            dateList.add(cursor);
            cursor = cursor.plusDays(1);
        }

        List<String> xAxis = new ArrayList<>();
        for (LocalDate d : dateList) {
            switch (d.getDayOfWeek()) {
                case MONDAY: xAxis.add("周一"); break;
                case TUESDAY: xAxis.add("周二"); break;
                case WEDNESDAY: xAxis.add("周三"); break;
                case THURSDAY: xAxis.add("周四"); break;
                case FRIDAY: xAxis.add("周五"); break;
                case SATURDAY: xAxis.add("周六"); break;
                case SUNDAY: xAxis.add("周日"); break;
                default: xAxis.add("");
            }
        }

        Map<String, Map<LocalDate, BigDecimal>> dailyMap = new LinkedHashMap<>();
        for (BasicDataEntity e : records) {
            String type = e.getAccountType();
            LocalDate day = e.getReportDate();
            if (type == null || day == null) continue;
            BigDecimal cost = Optional.ofNullable(e.getCost()).orElse(BigDecimal.ZERO);
            Map<LocalDate, BigDecimal> dayMap = dailyMap.computeIfAbsent(type, k -> new LinkedHashMap<>());
            dayMap.put(day, dayMap.getOrDefault(day, BigDecimal.ZERO).add(cost));
        }

        Map<String, List<BigDecimal>> series = new LinkedHashMap<>();
        String[] platforms = {"AD", "本地推", "千川"};
        for (String type : platforms) {
            List<BigDecimal> values = new ArrayList<>();
            Map<LocalDate, BigDecimal> dayMap = dailyMap.getOrDefault(type, new HashMap<>());
            for (LocalDate d : dateList) {
                values.add(dayMap.getOrDefault(d, BigDecimal.ZERO));
            }
            series.put(type, values);
        }

        result.put("xAxis", xAxis);
        result.put("series", series);
        result.put("dates", dateList.stream().map(LocalDate::toString).toList());
        return result;
    }

    @Override
    public Map<String, Object> getMonthlyFocus(String companyBelong) {
        Map<String, Object> result = new LinkedHashMap<>();

        LocalDate dataDate = LocalDate.now().minusDays(1);
        LocalDate start = dataDate.withDayOfMonth(1);
        LocalDate end = dataDate;

        QueryWrapper qw = QueryWrapper.create().ge("report_date", start).le("report_date", end);
        if (StrUtil.isNotBlank(companyBelong)) {
            qw.eq("company_belong", companyBelong);
        }

        List<BasicDataEntity> records = this.list(qw);
        if (records == null || records.isEmpty()) return result;

        Map<String, Map<String, List<BasicDataEntity>>> grouped = records.stream()
                .filter(e -> e.getAccountType() != null && e.getCustomerName() != null)
                .collect(Collectors.groupingBy(
                        BasicDataEntity::getAccountType,
                        Collectors.groupingBy(BasicDataEntity::getCustomerName)
                ));

        String[] platforms = {"AD", "本地推", "千川"};
        for (String accountType : platforms) {
            List<Map<String, Object>> rows = new ArrayList<>();
            Map<String, List<BasicDataEntity>> byCustomer = grouped.getOrDefault(accountType, new HashMap<>());

            for (Map.Entry<String, List<BasicDataEntity>> entry : byCustomer.entrySet()) {
                String customerName = entry.getKey();
                List<BasicDataEntity> list = entry.getValue();

                BigDecimal totalCost = BigDecimal.ZERO;
                BigDecimal totalEstimatedProfit = BigDecimal.ZERO;
                BigDecimal totalEstimatedRebate = BigDecimal.ZERO;
                BigDecimal totalActualRebateAmount = BigDecimal.ZERO;
                BigDecimal policyRate = BigDecimal.ZERO;
                BigDecimal actualRebateRate = BigDecimal.ZERO;

                for (BasicDataEntity e : list) {
                    totalCost = totalCost.add(Optional.ofNullable(e.getCost()).orElse(BigDecimal.ZERO));
                    totalEstimatedProfit = totalEstimatedProfit.add(Optional.ofNullable(e.getEstimatedProfit()).orElse(BigDecimal.ZERO));
                    totalEstimatedRebate = totalEstimatedRebate.add(Optional.ofNullable(e.getEstimatedRebate()).orElse(BigDecimal.ZERO));
                    totalActualRebateAmount = totalActualRebateAmount.add(Optional.ofNullable(e.getActualRebateAmount()).orElse(BigDecimal.ZERO));
                    if (e.getPolicyRate() != null) policyRate = e.getPolicyRate();
                    if (e.getActualRebateRate() != null) actualRebateRate = e.getActualRebateRate();
                }

                BigDecimal profitRate = BigDecimal.ZERO;
                if (totalCost.compareTo(BigDecimal.ZERO) > 0) {
                    profitRate = totalEstimatedRebate.multiply(BigDecimal.valueOf(100)).divide(totalCost, 2, RoundingMode.HALF_UP);
                }

                Map<String, Object> row = new LinkedHashMap<>();
                row.put("customerName", customerName);
                row.put("cost", totalCost);
                row.put("estimatedProfit", totalEstimatedProfit);
                row.put("profitRate", profitRate);
                row.put("policyRate", policyRate);
                row.put("estimatedRebate", totalEstimatedRebate);
                row.put("actualRebateRate", actualRebateRate);
                row.put("actualRebateAmount", totalActualRebateAmount);
                rows.add(row);
            }

            rows.sort((a, b) -> ((BigDecimal) b.get("cost")).compareTo((BigDecimal) a.get("cost")));
            result.put(accountType, rows);
        }

        return result;
    }

    @Override
    public List<Map<String, Object>> getIncentiveStats(String companyBelong) {
        List<Map<String, Object>> result = new ArrayList<>();

        Object[][] configs = {
                {
                        "年货节",
                        "2024-11-12", "2024-12-05", "2024-12-30", "2025-01-22",
                        "2025-11-12", "2025-12-05", "2025-12-30", "2026-02-10"
                },
                {
                        "38好物节",
                        "2025-02-16", "2025-02-25", "2025-02-27", "2025-03-08",
                        "2026-02-16", "2026-02-25", "2026-02-27", "2026-03-08"
                },
                {
                        "520&618",
                        "2025-03-12", "2025-04-18", "2025-05-12", "2025-06-18",
                        "2026-03-12", "2026-04-18", "2026-05-12", "2026-06-18"
                },
                {
                        "七夕",
                        "2025-07-14", "2025-07-29", "2025-08-14", "2025-08-29",
                        "2026-07-14", "2026-07-29", "2026-08-14", "2026-08-29"
                },
                {
                        "双十一",
                        "2025-08-01", "2025-08-13", "2025-09-16", "2025-11-11",
                        "2026-08-01", "2026-08-13", "2026-09-16", "2026-11-11"
                },
                {
                        "年中大促",
                        "2025-11-12", "2025-11-18", "2025-12-03", "2025-12-31",
                        "2026-11-12", "2026-11-18", "2026-12-03", "2026-12-31"
                }
        };

        for (Object[] row : configs) {
            String festivalName = (String) row[0];

            BigDecimal normal25 = getPeriodCost((String)row[1], (String)row[2], companyBelong);
            BigDecimal active25 = getPeriodCost((String)row[3], (String)row[4], companyBelong);

            BigDecimal normal26 = getPeriodCost((String)row[5], (String)row[6], companyBelong);
            BigDecimal active26 = getPeriodCost((String)row[7], (String)row[8], companyBelong);

            Map<String, Object> map = new LinkedHashMap<>();
            map.put("festival", festivalName);

            map.put("normal25", normal25);
            map.put("active25", active25);
            map.put("uplift25", calculateGrowthRate(normal25, active25));

            map.put("normal26", normal26);
            map.put("active26", active26);
            map.put("uplift26", calculateGrowthRate(normal26, active26));

            map.put("yoyActive", calculateGrowthRate(active25, active26));

            result.add(map);
        }

        return result;
    }

    private BigDecimal getPeriodCost(String startDate, String endDate, String companyBelong) {
        QueryWrapper qw = QueryWrapper.create()
                .select("SUM(cost)")
                .from(BasicDataEntity.class)
                .ge("report_date", startDate)
                .le("report_date", endDate);

        if (StrUtil.isNotBlank(companyBelong)) {
            qw.eq("company_belong", companyBelong);
        }

        Object obj = com.mybatisflex.core.row.Db.selectObject(qw);
        return obj == null ? BigDecimal.ZERO : new BigDecimal(obj.toString());
    }

    private BigDecimal calculateGrowthRate(BigDecimal base, BigDecimal current) {
        if (base == null || base.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }
        return current.subtract(base)
                .divide(base, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100));
    }

    private Map<String, BigDecimal> sumByType(List<BasicDataEntity> list) {
        Map<String, BigDecimal> map = new HashMap<>();
        if (list == null || list.isEmpty()) return map;
        for (BasicDataEntity e : list) {
            String type = e.getAccountType();
            if (type == null) continue;
            BigDecimal cost = Optional.ofNullable(e.getCost()).orElse(BigDecimal.ZERO);
            map.put(type, map.getOrDefault(type, BigDecimal.ZERO).add(cost));
        }
        return map;
    }

    @Override
    public Map<String, Object> getDateRange() {
        Map<String, Object> result = new LinkedHashMap<>();

        BasicDataEntity earliestRow = this.getOne(
                QueryWrapper.create().select("report_date").orderBy("report_date asc").limit(1)
        );
        LocalDate earliest = earliestRow != null ? earliestRow.getReportDate() : null;

        BasicDataEntity latestRow = this.getOne(
                QueryWrapper.create().select("report_date").orderBy("report_date desc").limit(1)
        );
        LocalDate latest = latestRow != null ? latestRow.getReportDate() : null;

        result.put("earliest", earliest != null ? earliest.toString() : "");
        result.put("latest",   latest != null ? latest.toString()   : "");

        return result;
    }

    @Override
    public Map<String, Object> getSummary(Map<String, Object> params) {
        QueryWrapper qw = QueryWrapper.create()
                .select(
                        "COALESCE(SUM(cost), 0) AS cost",
                        "COALESCE(SUM(estimated_rebate), 0) AS estimatedRebate",
                        "COALESCE(SUM(actual_rebate_amount), 0) AS actualRebateAmount",
                        "COALESCE(SUM(estimated_profit), 0) AS estimatedProfit"
                )
                .from(BasicDataEntity.class);

        if (params.get("reportDate") instanceof List<?> list && list.size() == 2) {
            qw.ge("report_date", list.get(0));
            qw.le("report_date", list.get(1));
        } else if (params.get("startDate") != null && params.get("endDate") != null) {
            qw.ge("report_date", params.get("startDate"));
            qw.le("report_date", params.get("endDate"));
        }

        if (notEmpty(params.get("companyBelong"))) qw.eq("company_belong", params.get("companyBelong"));
        if (notEmpty(params.get("year"))) qw.eq("year", params.get("year"));
        if (notEmpty(params.get("month"))) qw.eq("month", params.get("month"));
        if (notEmpty(params.get("quarter"))) qw.eq("quarter", params.get("quarter"));
        if (notEmpty(params.get("weekOfYear"))) qw.eq("week_of_year", params.get("weekOfYear"));
        if (notEmpty(params.get("accountType"))) qw.eq("account_type", params.get("accountType"));
        if (notEmpty(params.get("accountId"))) qw.eq("account_id", params.get("accountId"));
        if (notEmpty(params.get("advertiserId"))) qw.eq("advertiser_id", params.get("advertiserId"));

        if (notEmpty(params.get("customerName"))) qw.like("customer_name", params.get("customerName"));
        if (notEmpty(params.get("accountName"))) qw.like("account_name", params.get("accountName"));
        if (notEmpty(params.get("firstClass"))) qw.like("first_class", params.get("firstClass"));
        if (notEmpty(params.get("secondClass"))) qw.like("second_class", params.get("secondClass"));
        if (notEmpty(params.get("tag"))) qw.like("tag", params.get("tag"));
        if (notEmpty(params.get("biddingCategory"))) qw.like("bidding_category", params.get("biddingCategory"));

        com.mybatisflex.core.row.Row row = com.mybatisflex.core.row.Db.selectOneByQuery(qw);

        Map<String, Object> result = new LinkedHashMap<>();
        if (row != null && !row.isEmpty()) {
            result.put("cost", row.get("cost"));
            result.put("estimatedRebate", row.get("estimatedRebate"));
            result.put("actualRebateAmount", row.get("actualRebateAmount"));
            result.put("estimatedProfit", row.get("estimatedProfit"));
        } else {
            result.put("cost", BigDecimal.ZERO);
            result.put("estimatedRebate", BigDecimal.ZERO);
            result.put("actualRebateAmount", BigDecimal.ZERO);
            result.put("estimatedProfit", BigDecimal.ZERO);
        }

        return result;
    }

    private boolean notEmpty(Object obj) {
        return obj != null && !obj.toString().trim().isEmpty();
    }
}