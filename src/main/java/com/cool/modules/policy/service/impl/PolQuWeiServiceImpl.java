package com.cool.modules.policy.service.impl;

import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.metadata.entity.MetadataInfoEntity;
import com.cool.modules.metadata.mapper.MetadataInfoMapper;
import com.cool.modules.metadata.service.MetadataInfoService;
import com.cool.modules.policy.entity.PolQuWeiEntity;
import com.cool.modules.policy.entity.util.AdvancePayment;
import com.cool.modules.policy.entity.util.Rebate;
import com.cool.modules.policy.mapper.PolQuWeiMapper;
import com.cool.modules.policy.service.PolQuWeiService;
import com.cool.modules.policy.vo.PolicyVo;
import jakarta.annotation.Resource;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;
import io.micrometer.common.util.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

/**
 * 政策管理_趣为
 */
@Service
public class PolQuWeiServiceImpl extends BaseServiceImpl<PolQuWeiMapper, PolQuWeiEntity> implements PolQuWeiService {

    @Resource
    private MetadataInfoService metadataInfoService;

    @Resource
    private MetadataInfoMapper metadataInfoMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void policyDataInitialization() {
        List<MetadataInfoEntity> metadataInfoEntityList = metadataInfoService.list(
                new QueryWrapper().eq("model_id", "75958155751000145")
        );
        List<com.alibaba.fastjson2.JSONObject> baseDataList = metadataInfoMapper.selectAllForBase();

        List<PolQuWeiEntity> addList = new ArrayList<>();
        List<PolQuWeiEntity> updateList = new ArrayList<>();

        for (com.alibaba.fastjson2.JSONObject baseData : baseDataList) {
            PolQuWeiEntity policyEntity = buildPolicyEntityFromBaseData(baseData, metadataInfoEntityList);
            if (policyEntity == null) {
                continue;
            }
            if (policyEntity.getId() == null) {
                addList.add(policyEntity);
            } else {
                updateList.add(policyEntity);
            }
        }

        if (!addList.isEmpty()) {
            saveBatch(addList);
        }
        if (!updateList.isEmpty()) {
            updateBatch(updateList);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addAdvertiser(JSONObject requestParams) {
        String advertiserName = requestParams.getStr("advertiserName");
        String accountType = requestParams.getStr("accountType");

        if (StringUtils.isBlank(advertiserName) || StringUtils.isBlank(accountType)) {
            throw new RuntimeException("广告主名称和账户类型不能为空");
        }

        // 1. 查重逻辑：同名广告主 + 同账户类型 只能有一条
        long count = count(new QueryWrapper()
                .eq("advertiser_name", advertiserName)
                .eq("account_type", accountType));
        if (count > 0) {
            throw new RuntimeException("已存在相同 广告主+账户类型 配置，请勿重复添加");
        }

        // 2. 组装实体数据
        PolQuWeiEntity policyEntity = requestParams.toBean(PolQuWeiEntity.class);

        // 由于解绑了元数据表，广告主ID直接用雪花算法或不设（让数据库自增主键处理即可，此处假设不再强依赖独立的广告主ID，而是以主键代替）
        policyEntity.setAdvertiserId(System.currentTimeMillis());

        // 3. 垫付款顺延处理：今年 1/1 -> 今天
        policyEntity.setAdvancePayment(buildAdvancePaymentForThisYear(requestParams));

        // 4. 保存入库
        save(policyEntity);
    }

    @Override
    public Page policyPage(JSONObject requestParams, Page<PolicyVo> page) {
        QueryWrapper qw = new QueryWrapper();
        qw.select("qw_wei_policy.*").from("qw_wei_policy");

        if (requestParams != null) {
            if (StringUtils.isNotBlank(requestParams.getStr("advertiserName"))) {
                qw.and("qw_wei_policy.advertiser_name like ?", "%" + requestParams.getStr("advertiserName") + "%");
            }
            if (StringUtils.isNotBlank(requestParams.getStr("accountType"))) {
                qw.and("qw_wei_policy.account_type = ?", requestParams.getStr("accountType"));
            }
        }
        qw.orderBy("qw_wei_policy.create_time", false);
        return mapper.paginateAs(page, qw, PolicyVo.class);
    }

    @Override
    public List<PolicyVo> policyList(JSONObject requestParams) {
        QueryWrapper qw = new QueryWrapper();
        qw.select("qw_wei_policy.*").from("qw_wei_policy");

        if (requestParams != null) {
            if (StringUtils.isNotBlank(requestParams.getStr("advertiserName"))) {
                qw.and("qw_wei_policy.advertiser_name like ?", "%" + requestParams.getStr("advertiserName") + "%");
            }
            if (StringUtils.isNotBlank(requestParams.getStr("accountType"))) {
                qw.and("qw_wei_policy.account_type = ?", requestParams.getStr("accountType"));
            }
        }
        return mapper.selectListByQueryAs(qw, PolicyVo.class);
    }

    @Override
    @Scheduled(cron = "0 0 0 1 * ?")
    public void policyLongTimeCreate() {
        List<PolQuWeiEntity> policyList = list(new QueryWrapper().eq("is_long_time", 1));

        LocalDate firstDay = LocalDate.now().withDayOfMonth(1);
        LocalDate lastDay = LocalDate.now().with(TemporalAdjusters.lastDayOfMonth());
        LocalDate lastMonthLastDay = firstDay.minusDays(1);

        List<PolQuWeiEntity> updatedPolicyList = new ArrayList<>();
        for (PolQuWeiEntity policy : policyList) {
            policy.setNowRebate(rebateUpdateForLongTime(policy.getNowRebate(), firstDay, lastDay, lastMonthLastDay));
            policy.setNowRebateA(rebateUpdateForLongTime(policy.getNowRebateA(), firstDay, lastDay, lastMonthLastDay));
            policy.setNowRebateB(rebateUpdateForLongTime(policy.getNowRebateB(), firstDay, lastDay, lastMonthLastDay));
            policy.setAdvancePayment(advancePaymentUpdateForLongTime(policy.getAdvancePayment(), firstDay, lastDay, lastMonthLastDay));
            updatedPolicyList.add(policy);
        }

        if (!updatedPolicyList.isEmpty()) {
            updateBatch(updatedPolicyList);
        }
    }

    private PolQuWeiEntity buildPolicyEntityFromBaseData(com.alibaba.fastjson2.JSONObject baseData,
                                                         List<MetadataInfoEntity> metadataInfoEntityList) {
        String advertiserName = getSourceValue(baseData, "公司名称");
        String accountType = getSourceValue(baseData, "AD/千川/本地推/星图", "AD/千川/本地推");
        if (StringUtils.isBlank(advertiserName) || StringUtils.isBlank(accountType)) {
            return null;
        }

        PolQuWeiEntity existing = list(new QueryWrapper()
                .eq("advertiser_name", advertiserName)
                .eq("account_type", accountType)
                .limit(1)
        ).stream().findFirst().orElse(null);

        PolQuWeiEntity policyEntity = existing == null ? new PolQuWeiEntity() : existing;
        if (policyEntity.getId() == null) {
            policyEntity.setAdvertiserId(resolveAdvertiserId(advertiserName, metadataInfoEntityList));
        } else if (policyEntity.getAdvertiserId() == null) {
            policyEntity.setAdvertiserId(resolveAdvertiserId(advertiserName, metadataInfoEntityList));
        }

        policyEntity.setAdvertiserName(advertiserName);
        setIfNotBlank(getSourceValue(baseData, "客户简称", "集团名称/简称"), policyEntity::setAbbreviation);
        String openDateStr = getSourceValue(baseData, "开户时间");
        if (StringUtils.isNotBlank(openDateStr)) {
            try {
                String cleanDateStr = openDateStr.replace("/", "-");
                if (cleanDateStr.length() == 10) {
                    policyEntity.setOpenDate(java.time.LocalDate.parse(cleanDateStr).atStartOfDay());
                } else {
                    policyEntity.setOpenDate(java.time.LocalDateTime.parse(cleanDateStr.replace(" ", "T")));
                }
            } catch (Exception e) {
                // ignore
            }
        }
        setIfNotBlank(getSourceValue(baseData, "商务", "商务人员"), policyEntity::setBusinessman);
        setIfNotBlank(getSourceValue(baseData, "标签"), policyEntity::setTag);
        setIfNotBlank(getSourceValue(baseData, "千川品牌库", "是否千川品牌库"), policyEntity::setIsQianchuan);
        setIfNotBlank(getSourceValue(baseData, "AM"), policyEntity::setAm);
        setIfNotBlank(getSourceValue(baseData, "客户等级"), policyEntity::setAdvertiserLevel);
        setIfNotBlank(getSourceValue(baseData, "合作状态"), policyEntity::setCooperationStatus);
        setIfNotBlank(getSourceValue(baseData, "充值方式"), policyEntity::setPayMethods);
        setIfNotBlank(getSourceValue(baseData, "二代-名称", "二代 - 名称"), policyEntity::setSecondName);

        Double defaultRebate = parsePercentage(getSourceValue(baseData, "初始政策返点"));
        if (defaultRebate != null) {
            policyEntity.setDefaultRebate(defaultRebate);
        }

        List<Rebate> nowRebateList = new ArrayList<>();
        List<Rebate> nowRebateAList = new ArrayList<>();
        List<Rebate> nowRebateBList = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            processMonthlyRebateData(baseData, month, nowRebateList, nowRebateAList, nowRebateBList);
        }
        if (!nowRebateList.isEmpty()) {
            policyEntity.setNowRebate(nowRebateList);
        }
        if (!nowRebateAList.isEmpty()) {
            policyEntity.setNowRebateA(nowRebateAList);
        }
        if (!nowRebateBList.isEmpty()) {
            policyEntity.setNowRebateB(nowRebateBList);
        }

        List<AdvancePayment> advancePaymentList = buildAdvancePaymentFromBaseData(baseData);
        if (!advancePaymentList.isEmpty()) {
            policyEntity.setAdvancePayment(advancePaymentList);
        }

        setIfNotBlank(getSourceValue(baseData, "备注"), policyEntity::setRemark);
        if (policyEntity.getIsLongTime() == null) {
            policyEntity.setIsLongTime(1);
        }
        return policyEntity;
    }

    private Long resolveAdvertiserId(String advertiserName, List<MetadataInfoEntity> metadataInfoEntityList) {
        if (metadataInfoEntityList == null || metadataInfoEntityList.isEmpty()) {
            return null;
        }
        return metadataInfoEntityList.stream()
                .filter(res -> res.getAttributes() != null
                        && advertiserName.equals(res.getAttributes().getString("advertiser_name")))
                .findFirst()
                .map(MetadataInfoEntity::getId)
                .orElse(null);
    }

    private void processMonthlyRebateData(com.alibaba.fastjson2.JSONObject baseData, int month,
                                          List<Rebate> nowRebateList,
                                          List<Rebate> nowRebateAList,
                                          List<Rebate> nowRebateBList) {
        String monthKey = month + "月";
        String monthKeyA = month + "月-A";
        String monthKeyB = month + "月-B";

        if (StringUtils.isNotBlank(getSourceValue(baseData, monthKey))) {
            processRebateField(getSourceValue(baseData, monthKey), month, nowRebateList);
        }
        if (StringUtils.isNotBlank(getSourceValue(baseData, monthKeyA))) {
            processRebateField(getSourceValue(baseData, monthKeyA), month, nowRebateAList);
        }
        if (StringUtils.isNotBlank(getSourceValue(baseData, monthKeyB))) {
            processRebateField(getSourceValue(baseData, monthKeyB), month, nowRebateBList);
        }
    }

    private void processRebateField(String rebateStr, int month, List<Rebate> rebateList) {
        if (rebateStr == null || rebateStr.trim().isEmpty()) {
            return;
        }

        if (rebateStr.contains("=") && rebateStr.contains("/")) {
            processComplexRebateField(rebateStr, month, rebateList);
        } else {
            processSimpleRebateField(rebateStr, month, rebateList);
        }
    }

    private void processComplexRebateField(String rebateStr, int month, List<Rebate> rebateList) {
        String normalizedStr = rebateStr.replace("，", ",");
        String[] segments = normalizedStr.split(",");
        for (String segment : segments) {
            try {
                Rebate rebate = parseRebateSegment(segment, month);
                if (rebate != null) {
                    rebateList.add(rebate);
                }
            } catch (Exception ignored) {
            }
        }
    }

    private Rebate parseRebateSegment(String segment, int defaultMonth) {
        String[] parts = segment.split("=");
        if (parts.length != 2) {
            return null;
        }

        String dateRange = parts[0].trim();
        String percentage = parts[1].replace("%", "").trim();

        String[] dates = dateRange.split("-");
        if (dates.length != 2) {
            return null;
        }

        LocalDate startDate = parseDate(dates[0], defaultMonth);
        LocalDate endDate = parseDate(dates[1], defaultMonth);

        Rebate rebate = new Rebate();
        rebate.setStartDate(startDate);
        rebate.setEndDate(endDate);
        rebate.setRebateNum(parsePercentage(percentage));
        return rebate;
    }

    private void processSimpleRebateField(String rebateStr, int month, List<Rebate> rebateList) {
        try {
            Rebate rebate = createSimpleRebate(month, rebateStr);
            if (rebate != null) {
                rebateList.add(rebate);
            }
        } catch (Exception ignored) {
        }
    }

    private Rebate createSimpleRebate(int month, String percentageStr) {
        Double percentage = parsePercentage(percentageStr);
        if (percentage == null) {
            return null;
        }

        Rebate rebate = new Rebate();
        YearMonth yearMonth = YearMonth.of(Year.now().getValue(), month);
        rebate.setStartDate(yearMonth.atDay(1));
        rebate.setEndDate(yearMonth.atEndOfMonth());
        rebate.setRebateNum(percentage);
        return rebate;
    }

    private LocalDate parseDate(String dateStr, int defaultMonth) {
        String[] parts = dateStr.split("/");
        int month = parts.length > 1 ? Integer.parseInt(parts[0]) : defaultMonth;
        int day = Integer.parseInt(parts[parts.length - 1]);
        return LocalDate.of(Year.now().getValue(), month, day);
    }

    private Double parsePercentage(String percentageStr) {
        if (percentageStr == null || percentageStr.trim().isEmpty()) {
            return null;
        }
        try {
            String cleanStr = percentageStr.replace("%", "").trim();
            return cleanStr.isEmpty() ? null : Double.parseDouble(cleanStr) / 100;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private List<AdvancePayment> buildAdvancePaymentFromBaseData(com.alibaba.fastjson2.JSONObject baseData) {
        String apType = getSourceValue(baseData, "预付/垫款", "垫付/预付");
        if (StringUtils.isBlank(apType)) {
            return new ArrayList<>();
        }

        LocalDate today = LocalDate.now();
        LocalDate start = LocalDate.of(today.getYear(), 1, 1);
        YearMonth ym = YearMonth.from(start);
        YearMonth endYm = YearMonth.from(today);
        List<AdvancePayment> list = new ArrayList<>();

        while (!ym.isAfter(endYm)) {
            LocalDate monthStart = ym.atDay(1);
            LocalDate monthEnd = ym.atEndOfMonth();
            if (ym.equals(endYm) && monthEnd.isAfter(today)) {
                monthEnd = today;
            }

            AdvancePayment ap = new AdvancePayment();
            ap.setStartDate(monthStart);
            ap.setEndDate(monthEnd);
            ap.setAdvancePayment(apType);
            list.add(ap);

            ym = ym.plusMonths(1);
        }
        return list;
    }

    private String getSourceValue(com.alibaba.fastjson2.JSONObject baseData, String... keys) {
        if (baseData == null || keys == null) {
            return null;
        }
        for (String key : keys) {
            if (StringUtils.isBlank(key) || !baseData.containsKey(key)) {
                continue;
            }
            String value = baseData.getString(key);
            if (StringUtils.isNotBlank(value)) {
                return value.trim();
            }
        }
        return null;
    }

    private void setIfNotBlank(String value, java.util.function.Consumer<String> setter) {
        if (StringUtils.isNotBlank(value)) {
            setter.accept(value);
        }
    }

    // --- 以下为原有的工具方法（保持不变） ---

    private List<AdvancePayment> advancePaymentUpdateForLongTime(List<AdvancePayment> list, LocalDate firstDay, LocalDate lastDay, LocalDate lastMonthLastDay) {
        if (list == null) list = new ArrayList<>();
        boolean currentMonthExists = list.stream().anyMatch(r -> r.getStartDate() != null && r.getStartDate().getYear() == firstDay.getYear() && r.getStartDate().getMonthValue() == firstDay.getMonthValue());
        if (currentMonthExists) return list;
        if (list.isEmpty()) {
            AdvancePayment ap = new AdvancePayment();
            ap.setStartDate(firstDay); ap.setEndDate(lastDay); ap.setAdvancePayment("预付");
            list.add(ap); return list;
        }
        AdvancePayment last = list.get(list.size() - 1);
        String apType = StringUtils.isBlank(last.getAdvancePayment()) ? "预付" : last.getAdvancePayment();

        if (last.getEndDate() != null && last.getEndDate().equals(lastMonthLastDay)) {
            AdvancePayment ap = new AdvancePayment();
            ap.setStartDate(firstDay); ap.setEndDate(lastDay); ap.setAdvancePayment(apType);
            list.add(ap); return list;
        }
        AdvancePayment fixedLast = new AdvancePayment();
        fixedLast.setStartDate(last.getStartDate()); fixedLast.setEndDate(lastMonthLastDay); fixedLast.setAdvancePayment(apType);
        AdvancePayment ap = new AdvancePayment();
        ap.setStartDate(firstDay); ap.setEndDate(lastDay); ap.setAdvancePayment(apType);

        List<AdvancePayment> newList = new ArrayList<>(list.subList(0, list.size() - 1));
        newList.add(fixedLast); newList.add(ap);
        return newList;
    }

    private List<Rebate> rebateUpdateForLongTime(List<Rebate> rebateList, LocalDate firstDay, LocalDate lastDay, LocalDate lastMonthLastDay) {
        if (rebateList == null) rebateList = new ArrayList<>();
        Rebate rebate = new Rebate(); rebate.setStartDate(firstDay); rebate.setEndDate(lastDay);

        if (rebateList.isEmpty()) {
            rebate.setRebateNum(0.0); rebateList.add(rebate); return rebateList;
        }
        Rebate lastRebate = rebateList.get(rebateList.size() - 1);
        boolean currentMonthExists = rebateList.stream().anyMatch(r -> r.getStartDate().getMonth() == firstDay.getMonth() && r.getStartDate().getYear() == firstDay.getYear());
        if (currentMonthExists) return rebateList;

        if (lastRebate.getEndDate().equals(lastMonthLastDay)) {
            rebate.setRebateNum(lastRebate.getRebateNum()); rebateList.add(rebate); return rebateList;
        } else {
            Rebate fixedLastRebate = new Rebate();
            fixedLastRebate.setStartDate(lastRebate.getStartDate()); fixedLastRebate.setEndDate(lastMonthLastDay); fixedLastRebate.setRebateNum(lastRebate.getRebateNum());
            rebate.setRebateNum(lastRebate.getRebateNum());
            rebateList.subList(0, rebateList.size() - 1);
            rebateList.add(fixedLastRebate); rebateList.add(rebate);
        }
        return rebateList;
    }

    private List<AdvancePayment> buildAdvancePaymentForThisYear(JSONObject baseData) {
        String apType = baseData.getStr("advanceType"); // 假设前端传 advanceType
        if (StringUtils.isBlank(apType)) return new ArrayList<>();

        LocalDate today = LocalDate.now();
        LocalDate start = LocalDate.of(today.getYear(), 1, 1);
        YearMonth ym = YearMonth.from(start);
        YearMonth endYm = YearMonth.from(today);
        List<AdvancePayment> list = new ArrayList<>();

        while (!ym.isAfter(endYm)) {
            LocalDate monthStart = ym.atDay(1);
            LocalDate monthEnd = ym.atEndOfMonth();
            if (ym.equals(endYm) && monthEnd.isAfter(today)) monthEnd = today;

            AdvancePayment ap = new AdvancePayment();
            ap.setStartDate(monthStart); ap.setEndDate(monthEnd); ap.setAdvancePayment(apType);
            list.add(ap);
            ym = ym.plusMonths(1);
        }
        return list;
    }
}