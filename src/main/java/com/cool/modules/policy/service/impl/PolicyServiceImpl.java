package com.cool.modules.policy.service.impl;

import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.request.R;
import com.cool.modules.account.vo.AccountMonitorMonthVo;
import com.cool.modules.metadata.entity.MetadataInfoEntity;
import com.cool.modules.metadata.mapper.MetadataInfoMapper;
import com.cool.modules.metadata.service.MetadataInfoService;
import com.cool.modules.policy.entity.PolicyEntity;
import com.cool.modules.policy.entity.util.AdvancePayment;
import com.cool.modules.policy.entity.util.Rebate;
import com.cool.modules.policy.mapper.PolicyMapper;
import com.cool.modules.policy.service.PolicyService;
import com.cool.modules.policy.vo.PolicyVo;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.time.YearMonth;
import java.time.Year;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;

import static com.cool.modules.account.entity.table.AccountMonitorEntityTableDef.ACCOUNT_MONITOR_ENTITY;
import static com.cool.modules.metadata.entity.table.MetadataInfoEntityTableDef.METADATA_INFO_ENTITY;
import static com.cool.modules.policy.entity.table.PolicyEntityTableDef.POLICY_ENTITY;
import static com.mybatisflex.core.query.QueryMethods.column;
import static com.mybatisflex.core.query.QueryMethods.raw;

/**
 * 返点政策
 */
@Service
public class PolicyServiceImpl extends BaseServiceImpl<PolicyMapper, PolicyEntity> implements PolicyService {

    private MetadataInfoService metadataInfoService;
    private MetadataInfoMapper metadataInfoMapper;

    public PolicyServiceImpl(MetadataInfoService metadataInfoService,
                         MetadataInfoMapper metadataInfoMapper) {
        this.metadataInfoService  = metadataInfoService;
        this.metadataInfoMapper  = metadataInfoMapper;
    }

    /**
     * 政策数据初始化
     */
    public void policyDataInitialization() {
        // 1. 获取元数据列表和基础数据列表
        List<MetadataInfoEntity> metadataInfoEntityList = metadataInfoService.list(
                new QueryWrapper().eq("model_id", "75958155751000145"));
        List<JSONObject> baseDataList = metadataInfoMapper.selectAllForBase();

        List<PolicyEntity> policyEntityList = new ArrayList<>();

        // 2. 处理每条基础数据
        for (JSONObject baseData : baseDataList) {
            try {
                PolicyEntity policyEntity = processBaseData(baseData, metadataInfoEntityList);
                policyEntityList.add(policyEntity);
            } catch (Exception e) {
            }
        }

        // 3. 输出结果
        System.out.println(policyEntityList);
        saveBatch(policyEntityList);
    }

    private PolicyEntity processBaseData(JSONObject baseData,
                                         List<MetadataInfoEntity> metadataInfoEntityList) {
        // 1. 创建政策实体
        PolicyEntity policyEntity = new PolicyEntity();

        // 2. 设置广告主ID
        setAdvertiserId(policyEntity, baseData, metadataInfoEntityList);

        // 3. 设置基本信息
        policyEntity.setAccountType(baseData.getString("AD/千川/本地推"));
        policyEntity.setDefaultRebate(baseData.getDouble("初始政策返点"));
        policyEntity.setRemark(baseData.getString("备注"));

        // 4. 处理返点数据
        processComplexRebateData(policyEntity, baseData);

        // ✅【新增】处理垫付款：今年 1/1 -> 今天（整条数据同一个预付/垫付）
        policyEntity.setAdvancePayment(buildAdvancePaymentForThisYear(baseData));

        return policyEntity;
    }

    private void setAdvertiserId(PolicyEntity policyEntity,
                                 JSONObject baseData,
                                 List<MetadataInfoEntity> metadataInfoEntityList) {
        String companyName = baseData.getString("公司名称");
        Long advertiserId = metadataInfoEntityList.stream()
                .filter(res -> companyName.equals(res.getAttributes().getString("advertiser_name")))
                .findFirst()
                .map(MetadataInfoEntity::getId)
                .orElseThrow(() -> new NoSuchElementException("未找到匹配的广告商: " + companyName));
        policyEntity.setAdvertiserId(advertiserId);
    }

    /**
     * 处理包含复杂时间段的返点数据
     */
    private void processComplexRebateData(PolicyEntity policyEntity, JSONObject baseData) {
        List<Rebate> nowRebateList = new ArrayList<>();
        List<Rebate> nowRebateAList = new ArrayList<>();
        List<Rebate> nowRebateBList = new ArrayList<>();

        // 处理每个月的返点数据
        for (int month = 1; month <= 12; month++) {
            processMonthlyRebateData(baseData, month, nowRebateList, nowRebateAList, nowRebateBList);
        }

        policyEntity.setNowRebate(nowRebateList);
        policyEntity.setNowRebateA(nowRebateAList);
        policyEntity.setNowRebateB(nowRebateBList);
    }

    private void processMonthlyRebateData(JSONObject baseData, int month,
                                          List<Rebate> nowRebateList,
                                          List<Rebate> nowRebateAList,
                                          List<Rebate> nowRebateBList) {
        String monthKey = month + "月";
        String monthKeyA = month + "月-A";
        String monthKeyB = month + "月-B";

        // 处理主返点
        if (baseData.containsKey(monthKey))  {
            processRebateField(baseData.getString(monthKey),  month, nowRebateList);
        }

        // 处理A类返点
        if (baseData.containsKey(monthKeyA))  {
            processRebateField(baseData.getString(monthKeyA),  month, nowRebateAList);
        }

        // 处理B类返点
        if (baseData.containsKey(monthKeyB))  {
            processRebateField(baseData.getString(monthKeyB),  month, nowRebateBList);
        }
    }

    /**
     * 处理单个返点字段（支持简单百分比和复杂时间段格式）
     */
    private void processRebateField(String rebateStr, int month, List<Rebate> rebateList) {
        if (rebateStr == null || rebateStr.trim().isEmpty())  {
            return;
        }

        // 判断是否为复杂时间段格式（包含"="和"/"）
        if (rebateStr.contains("=")  && rebateStr.contains("/"))  {
            processComplexRebateField(rebateStr, month, rebateList);
        } else {
            processSimpleRebateField(rebateStr, month, rebateList);
        }
    }

    private void processComplexRebateField(String rebateStr, int month, List<Rebate> rebateList) {
        // 处理复杂格式："2/1-2/7=0%，2/8-2/28=2%"
        String normalizedStr = rebateStr.replace("，", ","); // 中文逗号转英文逗号
        String[] segments = normalizedStr.split(",");
        for (String segment : segments) {
            try {
                Rebate rebate = parseRebateSegment(segment, month);
                if (rebate != null) {
                    rebateList.add(rebate);
                }
            } catch (Exception e) {
            }
        }
    }

    private Rebate parseRebateSegment(String segment, int defaultMonth) {
        String[] parts = segment.split("=");
        if (parts.length  != 2) return null;

        String dateRange = parts[0].trim();
        String percentage = parts[1].replace("%", "").trim();

        String[] dates = dateRange.split("-");
        if (dates.length  != 2) return null;

        // 解析日期
        LocalDate startDate = parseDate(dates[0], defaultMonth);
        LocalDate endDate = parseDate(dates[1], defaultMonth);

        // 创建返点对象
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
        } catch (Exception e) {
        }
    }

    private Rebate createSimpleRebate(int month, String percentageStr) {
        Double percentage = parsePercentage(percentageStr);
        if (percentage == null) return null;

        Rebate rebate = new Rebate();
        YearMonth yearMonth = YearMonth.of(Year.now().getValue(),  month);
        rebate.setStartDate(yearMonth.atDay(1));
        rebate.setEndDate(yearMonth.atEndOfMonth());
        rebate.setRebateNum(percentage);

        return rebate;
    }

    /**
     * 解析日期（支持格式：2/1 或 2/28）
     */
    private LocalDate parseDate(String dateStr, int defaultMonth) {
        String[] parts = dateStr.split("/");
        int month = parts.length  > 1 ? Integer.parseInt(parts[0])  : defaultMonth;
        int day = Integer.parseInt(parts[parts.length  - 1]);
        return LocalDate.of(Year.now().getValue(),  month, day);
    }

    /**
     * 将百分比字符串转换为Double
     */
    private Double parsePercentage(String percentageStr) {
        if (percentageStr == null || percentageStr.trim().isEmpty())  {
            return null;
        }
        try {
            // 去除百分号并转换为小数
            String cleanStr = percentageStr.replace("%",  "").trim();
            return cleanStr.isEmpty()  ? null : Double.parseDouble(cleanStr)  / 100;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public Page policyPage(cn.hutool.json.JSONObject requestParams, Page<PolicyVo> page) {
        QueryWrapper qw = new QueryWrapper();

        // 基础查询字段
        qw.select(
                POLICY_ENTITY.ALL_COLUMNS,
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.advertiser_name'))").as("advertiserName"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.last_use_date'))").as("lastUseDate"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.abbreviation'))").as("abbreviation"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.open_date'))").as("openDate"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.tag'))").as("tag"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.businessman'))").as("businessman"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.am'))").as("am"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.is_qianchuan'))").as("isQianchuan"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.advertiser_level'))").as("advertiserLevel"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.cooperation_status'))").as("cooperationStatus"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.pay_methods'))").as("payMethods"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.second_name'))").as("secondName")
                ).from(POLICY_ENTITY)
                .leftJoin(METADATA_INFO_ENTITY).as("meta")// leftJoin 连表查询
                .on(POLICY_ENTITY.ADVERTISER_ID.eq(
                        METADATA_INFO_ENTITY.ID));

        // 根据requestParams添加查询条件
        if (requestParams != null) {

            // 广告主名称
            if (requestParams.containsKey("advertiserId"))  {
                qw.and(POLICY_ENTITY.ADVERTISER_ID
                        .eq(requestParams.getLong("advertiserId")));
            }
            // 广告主类型
            if (requestParams.containsKey("accountType"))  {
                qw.and(POLICY_ENTITY.ACCOUNT_TYPE.eq(requestParams.getStr("accountType")));
            }
        }

        // 执行分页查询并映射到VO
        return mapper.paginateAs(page,  qw, PolicyVo.class);
    }

    public List<PolicyVo> policyList(cn.hutool.json.JSONObject requestParams) {
        QueryWrapper qw = new QueryWrapper();

        // 基础查询字段
        qw.select(
                        POLICY_ENTITY.ALL_COLUMNS,
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.advertiser_name'))").as("advertiserName"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.last_use_date'))").as("lastUseDate"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.abbreviation'))").as("abbreviation"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.open_date'))").as("openDate"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.tag'))").as("tag"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.businessman'))").as("businessman"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.am'))").as("am"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.is_qianchuan'))").as("isQianchuan"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.advertiser_level'))").as("advertiserLevel"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.cooperation_status'))").as("cooperationStatus"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.pay_methods'))").as("payMethods"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.second_name'))").as("secondName")
                ).from(POLICY_ENTITY)
                .leftJoin(METADATA_INFO_ENTITY).as("meta")// leftJoin 连表查询
                .on(POLICY_ENTITY.ADVERTISER_ID.eq(
                        METADATA_INFO_ENTITY.ID));

        // 根据requestParams添加查询条件
        if (requestParams != null) {

            // 广告主名称
            if (requestParams.containsKey("advertiserId"))  {
                qw.and(POLICY_ENTITY.ADVERTISER_ID
                        .eq(requestParams.getLong("advertiserId")));
            }
            // 广告主类型
            if (requestParams.containsKey("accountType"))  {
                qw.and(POLICY_ENTITY.ACCOUNT_TYPE.eq(requestParams.getStr("accountType")));
            }
        }

        // 执行分页查询并映射到VO
        return mapper.selectListByQueryAs( qw, PolicyVo.class);
    }

    public List<PolicyVo> getAdvertiser() {
//        QueryWrapper qw = new QueryWrapper();

//        // 基础查询字段
//        qw.select(
//                        METADATA_INFO_ENTITY.ID.as("advertiserId"),
//                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.advertiser_name'))").as("advertiserName"),
//                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.abbreviation'))").as("abbreviation"),
//                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.open_date'))").as("openDate"),
//                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.tag'))").as("tag"),
//                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.businessman'))").as("businessman"),
//                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.am'))").as("am"),
//                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.is_qianchuan'))").as("isQianchuan"),
//                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.advertiser_level'))").as("advertiserLevel"),
//                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.cooperation_status'))").as("cooperationStatus"),
//                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.pay_methods'))").as("payMethods"),
//                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.second_name'))").as("secondName")
//                ).from(METADATA_INFO_ENTITY).as("meta").where("meta.model_id = '75958155751000145'");

        List<MetadataInfoEntity> metadataList = metadataInfoService.list(
            new QueryWrapper().create().eq(MetadataInfoEntity::getModelId,"75958155751000145")
        );
        List<PolicyVo> policyVos = new ArrayList<>();
        metadataList.forEach(meta->{
            PolicyVo policyVo = new PolicyVo();
            policyVo.setAdvertiserId(meta.getId());
            policyVo.setAdvertiserName(meta.getAttributes().getString("advertiser_name"));
            policyVos.add(policyVo);
        });

        // 执行分页查询并映射到VO
        return policyVos;
    }

    @Scheduled(cron = "0 0 0 1 * ?")
    public void policyLongTimeCreate() {
        // 获取长期政策的数组
        List<PolicyEntity> policyList = list(
                new QueryWrapper().eq("is_long_time", 1)
        );
        // 获取本月区间
        LocalDate firstDay = LocalDate.now().withDayOfMonth(1);
        LocalDate lastDay = LocalDate.now().with(TemporalAdjusters.lastDayOfMonth());
        LocalDate lastMonthLastDay = firstDay.minusDays(1);

        List<PolicyEntity> updatedPolicyList = new ArrayList<>();
        // 为长期政策数数组更新本月长期政策
        for (PolicyEntity policy : policyList) {
            // 需要对返点/返点A/返点B均进行操作
           List nowRebate = rebateUpdateForLongTime(policy.getNowRebate(), firstDay, lastDay, lastMonthLastDay);
           List nowRebateA = rebateUpdateForLongTime(policy.getNowRebateA(), firstDay, lastDay, lastMonthLastDay);
           List nowRebateB = rebateUpdateForLongTime(policy.getNowRebateB(), firstDay, lastDay, lastMonthLastDay);
           // 覆盖原有返点数据
            policy.setNowRebate(nowRebate);
            policy.setNowRebateA(nowRebateA);
            policy.setNowRebateB(nowRebateB);

            // ✅【新增】垫付款顺延（跟随上一条的 advancePayment 字段）
            List<AdvancePayment> ap =
                    advancePaymentUpdateForLongTime(policy.getAdvancePayment(), firstDay, lastDay, lastMonthLastDay);
            policy.setAdvancePayment(ap);

            updatedPolicyList.add(policy);
        }

        if (updatedPolicyList.size() > 0) {
            updateBatch(updatedPolicyList);
        }
    }

    /**
     * 长期政策 - 垫付款顺延
     * 规则：
     * 1) 本月已存在 -> 不动
     * 2) 无历史 -> 本月生成一条（类型先给空字符串或默认值，看你业务；这里用 "预付" 更稳）
     * 3) 上月未补到月底 -> 先补到上月月底，再追加本月
     * 4) 本月 endDate 仍然给 lastDay（你原 long time 的策略就是按自然月）
     */
    public List<AdvancePayment> advancePaymentUpdateForLongTime(
            List<AdvancePayment> list,
            LocalDate firstDay,
            LocalDate lastDay,
            LocalDate lastMonthLastDay
    ) {
        if (list == null) {
            list = new ArrayList<>();
        }

        // 1) 本月已存在，直接返回
        boolean currentMonthExists = list.stream().anyMatch(r ->
                r.getStartDate() != null &&
                        r.getStartDate().getYear() == firstDay.getYear() &&
                        r.getStartDate().getMonthValue() == firstDay.getMonthValue()
        );
        if (currentMonthExists) {
            return list;
        }

        // 2) 无历史：直接补本月（类型给个默认值，避免前端空导致无法新增/展示）
        if (list.isEmpty()) {
            AdvancePayment ap = new AdvancePayment();
            ap.setStartDate(firstDay);
            ap.setEndDate(lastDay);
            ap.setAdvancePayment("预付"); // 你也可以改成 "" 或 "垫付"，看你默认策略
            list.add(ap);
            return list;
        }

        // 3) 有历史：取最后一条
        AdvancePayment last = list.get(list.size() - 1);

        String apType = (last.getAdvancePayment() == null || last.getAdvancePayment().isBlank())
                ? "预付"
                : last.getAdvancePayment();

        // 3.1 上月数据已到月底：直接追加本月
        if (last.getEndDate() != null && last.getEndDate().equals(lastMonthLastDay)) {

            AdvancePayment ap = new AdvancePayment();
            ap.setStartDate(firstDay);
            ap.setEndDate(lastDay);
            ap.setAdvancePayment(apType);

            list.add(ap);
            return list;
        }

        // 3.2 上月数据未到月底：先补齐上月最后一条到上月月底，再追加本月
        AdvancePayment fixedLast = new AdvancePayment();
        fixedLast.setStartDate(last.getStartDate());
        fixedLast.setEndDate(lastMonthLastDay);
        fixedLast.setAdvancePayment(apType);

        AdvancePayment ap = new AdvancePayment();
        ap.setStartDate(firstDay);
        ap.setEndDate(lastDay);
        ap.setAdvancePayment(apType);

        // ✅ 注意：你原 rebate 这里写了 subList 但没真正删除；这里用“重建列表”避免重复
        List<AdvancePayment> newList = new ArrayList<>(list.subList(0, list.size() - 1));
        newList.add(fixedLast);
        newList.add(ap);

        return newList;
    }


    public List<Rebate> rebateUpdateForLongTime(List<Rebate> rebateList,LocalDate firstDay,LocalDate lastDay,LocalDate lastMonthLastDay){
        Rebate rebate = new Rebate();
        rebate.setStartDate(firstDay);
        rebate.setEndDate(lastDay);
        // 情况1: 无历史数据
        if (rebateList.size() == 0) {
            rebate.setRebateNum(0.0);
            rebateList.add(rebate);
            return rebateList;
        }

        Rebate lastRebate = rebateList.get(rebateList.size() - 1);

        // 检查本月数据是否已存在
        boolean currentMonthExists = rebateList.stream()
                .anyMatch(r -> r.getStartDate().getMonth()  == firstDay.getMonth()
                        && r.getStartDate().getYear()  == firstDay.getYear());
        if (currentMonthExists) {
            return rebateList; // 直接返回原数据，不做任何修改
        }

        // 情况2: 上月数据已到月底，直接添加本月数据
        if (lastRebate.getEndDate().equals(lastMonthLastDay)){
            rebate.setRebateNum(lastRebate.getRebateNum());
            rebateList.add(rebate);
            return rebateList;
        } else { // 情况3: 上月数据未到月底
            // 3.1 补全上月数据至月末
            Rebate fixedLastRebate = new Rebate();
            fixedLastRebate.setStartDate(lastRebate.getStartDate());
            fixedLastRebate.setEndDate(lastMonthLastDay);
            fixedLastRebate.setRebateNum(lastRebate.getRebateNum());

            // 3.2 添加本月数据
            rebate.setRebateNum(lastRebate.getRebateNum());

            // 构建新列表（保留除最后一条外的历史数据）
            rebateList.subList(0,  rebateList.size()  - 1);
            rebateList.add(fixedLastRebate);
            rebateList.add(rebate);
        }
        return rebateList;
    }

    /**
     * ========================
     * 垫付款生成：今年 1/1 -> 今天
     * 整条数据 advancePayment 类型统一跟随 baseData 的「预付/垫款」
     * ========================
     */
    private List<AdvancePayment> buildAdvancePaymentForThisYear(JSONObject baseData) {

        String apType = baseData.getString("预付/垫款"); // 预付 / 垫付
        if (apType == null || apType.isBlank()) {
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

            // ✅ 最后一个月：截断到今天，避免出现 12.01-12.30 这种“未来”区间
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

}