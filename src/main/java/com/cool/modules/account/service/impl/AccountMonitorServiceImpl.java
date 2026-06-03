package com.cool.modules.account.service.impl;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import cn.hutool.core.convert.Convert;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.publics.feishu.FeiShuEnum;
import com.cool.core.publics.oceanEngine.OceanEngineClient;
import com.cool.core.request.R;
import com.cool.modules.account.dto.AccountUseStatDto;
import com.cool.modules.account.dto.PushUseRateForFeiShuDto;
import com.cool.modules.account.entity.AccountMonitorEntity;
import com.cool.modules.account.mapper.AccountMonitorMapper;
import com.cool.modules.account.service.AccountMonitorService;
import com.cool.modules.account.vo.*;
import com.cool.modules.general.entity.TokenEntity;
import com.cool.modules.general.service.TokenService;
import com.cool.modules.metadata.entity.MetadataInfoEntity;
import com.cool.modules.metadata.service.MetadataInfoService;
import com.cool.modules.metamodel.entity.MetamodelInfoEntity;
import com.cool.modules.metamodel.mapper.MetamodelInfoMapper;
import com.cool.modules.metamodel.service.MetamodelInfoService;
import com.cool.modules.policy.entity.util.Rebate;
import com.cool.modules.policy.service.PolicyService;
import com.cool.modules.policy.vo.PolicyVo;
import com.lark.oapi.Client;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.If;
import com.mybatisflex.core.query.QueryWrapper;
import com.google.gson.JsonParser;
import com.lark.oapi.core.utils.Jsons;
import com.lark.oapi.service.im.v1.model.*;

import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import com.lark.oapi.core.request.RequestOptions;

import okhttp3.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import static com.cool.modules.account.entity.table.AccountMonitorEntityTableDef.ACCOUNT_MONITOR_ENTITY;
import static com.cool.modules.metadata.entity.table.MetadataInfoEntityTableDef.METADATA_INFO_ENTITY;
import static com.mybatisflex.core.query.QueryMethods.*;
import static com.mybatisflex.core.query.QueryMethods.column;

/**
 * 客户监控
 */
@Service
public class AccountMonitorServiceImpl extends BaseServiceImpl<AccountMonitorMapper, AccountMonitorEntity> implements AccountMonitorService {

    private static final Logger log = LoggerFactory.getLogger(AccountMonitorServiceImpl.class);
    private static final String COST_REPORT_URL = "https://api.oceanengine.com/open_api/2/agent/adv/cost_report/list/query/";
    private static final int COST_REPORT_PAGE_SIZE = 100;
    private final MetamodelInfoService metamodelInfoService;
    private MetadataInfoService metadataInfoService;
    private AccountMonitorService accountMonitorService;
    private PolicyService policyService;
    private final RestTemplate restTemplate;
    private TokenService tokenService;


    public AccountMonitorServiceImpl(RestTemplate restTemplate, MetadataInfoService metadataInfoService, final MetamodelInfoService metamodelInfoService,
                                     PolicyService policyService,TokenService tokenService) {
        this.restTemplate  = restTemplate;
        this.metadataInfoService  = metadataInfoService;
        this.metamodelInfoService = metamodelInfoService;
        this.policyService = policyService;
        this.tokenService = tokenService;
    }

    /**
     * 更新账户日均数据
     * @return T/F
     */
    @Transactional
    @Override
    public R saveAccountDay() throws Exception {
        try {
            // 调用看板接口,获取当日客户消耗数据
            List<MetadataInfoEntity> metadataInfoEntityList = new ArrayList<>();
            // 1. 调用外部接口获取账户元数据
            String apiUrl = "http://172.16.1.111:8080/api/feishu/syncYunshuAccount";
            ResponseEntity<JSONObject> response = restTemplate.exchange(
                    apiUrl,
                    HttpMethod.GET,
                    null,
                    new ParameterizedTypeReference<>() {} // Java 10+ 类型推断
            );
            JSONObject jsonObject = response.getBody();

            if (jsonObject == null || jsonObject.isEmpty())  {
                throw new RuntimeException("接口返回数据为空");
            }
            // 获取昨日消耗数据
            List<Map<String, Object>> yesList = (List<Map<String, Object>>) jsonObject.get("accountCountYesterday");
            // 获取上月标签数据(第一次+系统计算)
            List<Map<String, Object>> lastMonthList = (List<Map<String, Object>>) jsonObject.get("tagData");

            // 获取昨日日期
            LocalDate today = LocalDate.now();
            LocalDate yesterday = LocalDate.now().minusDays(1);
            // 新增/修改 昨日消耗数据
            // 获取昨日数组
            List<AccountMonitorEntity> yesOldList = list(
                    QueryWrapper.create()
                            .where(AccountMonitorEntity::getGetDate).eq(yesterday)
            );
            List<AccountMonitorEntity> yesAddList = new ArrayList<>(); // 昨日新增数组
            List<AccountMonitorEntity> yesUpdateList = new ArrayList<>(); // 昨日新增数组

            // 提取数据库中已存在数据的ID集合
            Set<Long> existingIds = yesOldList.stream()
                    .map(AccountMonitorEntity::getAccountId)
                    .collect(Collectors.toSet());
            // 创建accountId到实体的映射，便于查找
            Map<Long, AccountMonitorEntity> existingEntityMap = yesOldList.stream()
                    .collect(Collectors.toMap(AccountMonitorEntity::getAccountId,  Function.identity()));
            // 遍历传入的昨日数据
            yesList.forEach(jsonData->{
                Long id = toLong(jsonData.get("id"));
                if (id == null) {
                    return;
                }
                // 更新末消数据 找到账户对应的广告主
                MetadataInfoEntity account = metadataInfoService.getById(id);
                if (account != null && account.getParentId() != null){
                    Long parentId = account.getParentId();
                    MetadataInfoEntity adv = metadataInfoService.getById(parentId);
                    if (adv != null){
                        JSONObject attribute = adv.getAttributes();
                        attribute.put("last_use_date",yesterday);
                        adv.setAttributes(attribute);
                        metadataInfoService.saveOrUpdate(adv);
                    }
                }
                // 转换为实体对象
                AccountMonitorEntity entity = convertJsonToEntity(jsonData,yesterday); // 需要实现这个方法
                if (existingIds.contains(id))  {
                    // ID已存在，放入更新列表
                    AccountMonitorEntity oldEntity = existingEntityMap.get(id);
                    entity.setId(oldEntity.getId());  // 保留原有ID
                    yesUpdateList.add(entity);
                } else {
                    // ID不存在，放入新增列表
                    yesAddList.add(entity);
                }
            });

            // 更新上月标签(昨日的上月)(若今天是本月第一天则取昨日当月)
            LocalDate firstDayOfLastMonth;
            LocalDate lastDayOfLastMonth;
            if (today.getDayOfMonth()  == 1) {
                // 如果昨日是本月1号，说明跨月了，取昨日本月（即实际的上月）
                firstDayOfLastMonth = yesterday.withDayOfMonth(1);
                lastDayOfLastMonth = yesterday;
            } else {
                // 如果昨日不是本月1号，说明没有跨月，正常取上月
                firstDayOfLastMonth = yesterday.minusMonths(1).withDayOfMonth(1);
                lastDayOfLastMonth = yesterday.withDayOfMonth(1).minusDays(1);
            }

            // 查询上个月全月数据
            List<AccountMonitorEntity> lastMonthFullData = list(
                    QueryWrapper.create()
                            .where(AccountMonitorEntity::getGetDate)
                            .between(firstDayOfLastMonth, lastDayOfLastMonth)
            );

            // 创建需要更新的实体列表
            List<AccountMonitorEntity> lastMonthUpdateList = new ArrayList<>();

            // 构建accountId到实体的映射，提高查找效率
            Map<Long, List<AccountMonitorEntity>> accountIdToEntities = lastMonthFullData.stream()
                    .collect(Collectors.groupingBy(AccountMonitorEntity::getAccountId));

            // 处理上月标签数据
            lastMonthList.forEach(lastJsonData  -> {
                // 安全获取ID
                Long accountId = lastJsonData.get("id")  != null ?
                        ((Number)lastJsonData.get("id")).longValue()  : null;

                if (accountId == null) {
                    return;
                }

                // 从映射中获取对应实体
                List<AccountMonitorEntity> matchedEntities = accountIdToEntities.get(accountId);
                if (matchedEntities != null && !matchedEntities.isEmpty())  {
                    // 获取标签值
                    String monthFirstShowTag = lastJsonData.get("monthFirstShowTag")  != null ?
                            lastJsonData.get("monthFirstShowTag").toString()  : null;
                    String showTag = lastJsonData.get("showTag")  != null ?
                            lastJsonData.get("showTag").toString()  : null;

                    // 更新实体
                    matchedEntities.forEach(entity  -> {
                        entity.setMonthFirstShowTag(monthFirstShowTag);
                        entity.setShowTag(showTag);
                    });
                    lastMonthUpdateList.addAll(matchedEntities);
                }
            });
            // 合并所有需要保存/更新的列表
            List<AccountMonitorEntity> allEntitiesToSave = new ArrayList<>(yesAddList.size()  + yesUpdateList.size()  + lastMonthUpdateList.size());
            allEntitiesToSave.addAll(yesAddList);
            allEntitiesToSave.addAll(yesUpdateList);
            allEntitiesToSave.addAll(lastMonthUpdateList);

            // 一次性批量保存（如果总数量不超过数据库批量操作限制）
            if (!allEntitiesToSave.isEmpty())  {
                saveOrUpdateBatch(allEntitiesToSave,500);
            }

            return R.ok();  // 明确返回R对象
        } catch (Exception e) {
            return R.error(500,  "操作失败: " + e.getMessage());
        }
    }


    /**
     * 更新账户日均数据 - 时间跨度
     * @return T/F
     */
    @Transactional
    @Override
    public R saveAccountDayTime() throws Exception {
        try {
            // 调用看板接口,获取当日客户消耗数据
            List<MetadataInfoEntity> metadataInfoEntityList = new ArrayList<>();
            // 1. 调用外部接口获取账户元数据
            String apiUrl = "http://172.16.1.111:8080/api/feishu/syncYunshuAccountTime";
            ResponseEntity<JSONObject> response = restTemplate.exchange(
                    apiUrl,
                    HttpMethod.GET,
                    null,
                    new ParameterizedTypeReference<>() {} // Java 10+ 类型推断
            );
            JSONObject jsonObject = response.getBody();

            if (jsonObject == null || jsonObject.isEmpty())  {
                throw new RuntimeException("接口返回数据为空");
            }
            // 获取昨日消耗数据
            List<Map<String, Object>> list = (List<Map<String, Object>>) jsonObject.get("accountCountYesterday");

            list.forEach(yes->{
                // 获取昨日日期
                String dateStr = yes.get("date").toString();
                LocalDate yesterday = LocalDate.parse(dateStr);

                // 获取昨日数组
                List<Map<String, Object>> yesList = (List<Map<String, Object>>) yes.get("data");
                if (yesList == null || yesList.isEmpty())  {
                    return;
                }
                // 新增/修改 昨日消耗数据
                // 获取昨日数组
                List<AccountMonitorEntity> yesOldList = list(
                        QueryWrapper.create()
                                .where(AccountMonitorEntity::getGetDate).eq(yesterday)
                );
                List<AccountMonitorEntity> yesAddList = new ArrayList<>(); // 昨日新增数组
                List<AccountMonitorEntity> yesUpdateList = new ArrayList<>(); // 昨日新增数组

                // 提取数据库中已存在数据的ID集合
                Set<Long> existingIds = yesOldList.stream()
                        .map(AccountMonitorEntity::getAccountId)
                        .collect(Collectors.toSet());
                // 创建accountId到实体的映射，便于查找
                Map<Long, AccountMonitorEntity> existingEntityMap = yesOldList.stream()
                        .collect(Collectors.toMap(AccountMonitorEntity::getAccountId,  Function.identity()));
                // 遍历传入的昨日数据
                for (int i = 0; i < yesList.size(); i++) {
                    Map<String, Object> jsonData = yesList.get(i);
                    Long id = toLong(jsonData.get("id"));
                    if (id == null) {
                        continue;
                    }
                    // 转换为实体对象
                    AccountMonitorEntity entity = convertJsonToEntity(jsonData,yesterday); // 需要实现这个方法
                    entity.setL1dPerformanceCost(null);
                    entity.setMonthBiddingCost(null);
                    entity.setOperationTag(null);
                    entity.setShowTag(null);
                    entity.setMonthFirstShowTag(null);
                    if (existingIds.contains(id))  {
                        // ID已存在，放入更新列表
                        AccountMonitorEntity oldEntity = existingEntityMap.get(id);
                        entity.setId(oldEntity.getId());  // 保留原有ID
                        yesUpdateList.add(entity);
                    } else {
                        // ID不存在，放入新增列表
                        yesAddList.add(entity);
                    }
                }

                // 合并所有需要保存/更新的列表
                List<AccountMonitorEntity> allEntitiesToSave = new ArrayList<>(yesAddList.size()  + yesUpdateList.size());
                allEntitiesToSave.addAll(yesAddList);
                allEntitiesToSave.addAll(yesUpdateList);

                // 一次性批量保存（如果总数量不超过数据库批量操作限制）
                if (!allEntitiesToSave.isEmpty())  {
                    saveOrUpdateBatch(allEntitiesToSave,500);
                }
            });
        } catch (Exception e) {
            return R.error(500,  "操作失败: " + e.getMessage());
        }
        return R.ok();  // 明确返回R对象
    }

    private AccountMonitorEntity convertJsonToEntity(Map<String, Object> json, LocalDate yesterday) {
        AccountMonitorEntity entity = new AccountMonitorEntity();
        entity.setAccountId(toLong(json.get("id")));
        entity.setGetDate(yesterday);
        entity.setFirstClass(toStr(json.get("first_industry_name")));
        entity.setSecondClass(toStr(json.get("second_industry_name")));
        entity.setOperationTag(toStr(json.get("operation_tag")));
        BigDecimal monthBiddingCost = toBigDecimal(json.get("cash_cost_all"), BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        entity.setYesCashCostAll(monthBiddingCost.doubleValue());
        BigDecimal l1dBiddingCost = toBigDecimal(json.get("l1d_performance_cost"), BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        entity.setL1dPerformanceCost(l1dBiddingCost.doubleValue());
        // 优化后的数值处理代码
        Double selfCount = getDoubleSafely(json, "self_count");
        Double proxyCount = getDoubleSafely(json, "proxy_count");
        Double otherCount = getDoubleSafely(json, "other_count");
        entity.setSelfCount(selfCount);
        entity.setProxyCount(proxyCount);
        entity.setOtherCount(otherCount);
        // 计算VP比率(代理操作占比)
        double totalVp = proxyCount + otherCount;
        if (totalVp > 0) {
            double vpRatio = proxyCount / totalVp;
            entity.setYesVpRatio(Math.round(vpRatio  * 100.0) / 100.0);  // 保留两位小数
        }else {
            entity.setYesVpRatio(null);
        }

        // 月维度属性
        entity.setMonthCashCostAll(toDoubleOrNull(json.get("mon_cash_cost_all"))); // 当月总消耗
        entity.setMonthBiddingCost(toDoubleOrNull(json.get("mon_month_bidding_cost"))); // 当月竞价消耗
        // 优化后的数值处理代码
        Double monSelfCount = getDoubleSafely(json, "mon_self_count");
        Double monProxyCount = getDoubleSafely(json, "mon_proxy_count");
        Double monOtherCount = getDoubleSafely(json, "mon_other_count");
        entity.setMonSelfCount(monSelfCount); // 当月自运营操作数
        entity.setMonProxyCount(monProxyCount); // 当月VPN操作数
        entity.setMonOtherCount(monOtherCount); // 当月他人操作数
        // 计算VP比率(代理操作占比)
        double monTotalVp = monProxyCount + monOtherCount;
        if (monTotalVp > 0) {
            double vpRatioMon = monProxyCount / monTotalVp;
            entity.setMonthVpRatio(Math.round(vpRatioMon  * 100.0) / 100.0);  // 保留两位小数
        }else {
            entity.setYesVpRatio(null);
        }
        // 计算自运营比率
        double monTotalSelf = monSelfCount + monOtherCount + monProxyCount;
        if (monTotalSelf > 0) {
            double selfRatioMon = (monSelfCount + monProxyCount) / monTotalSelf;
            entity.setMonthOperationRatio(Math.round(selfRatioMon  * 100.0) / 100.0);  // 保留两位小数
        }else {
            entity.setYesVpRatio(null);
        }
        return entity;
    }

    // 安全获取Double值的方法
    private Double getDoubleSafely(Map<String, Object> json, String key) {
        return toDouble(json.get(key), 0.0);
    }

    String l1dPerformanceCostColumn = "CASE WHEN DATE(latest.latest_date)  = DATE_SUB(CURDATE(), INTERVAL 1 DAY) THEN account.l1d_performance_cost ELSE 0 END"; //昨日消耗逻辑
    // 客户账户-月度
    private QueryWrapper monthQw() {
        QueryWrapper qw = new QueryWrapper();
        // 子查询1：获取每个账户每月的最后日期
        QueryWrapper latestDateQuery = select(
                ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID,
                dateFormat(ACCOUNT_MONITOR_ENTITY.GET_DATE, "%Y-%m").as("y_month"),
                max(ACCOUNT_MONITOR_ENTITY.GET_DATE).as("latest_date")
        )
                .from(ACCOUNT_MONITOR_ENTITY)
                .groupBy(
                        ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID,
                        dateFormat(ACCOUNT_MONITOR_ENTITY.GET_DATE, "%Y-%m")
                );

        // 子查询2：获取MetadataInfo的attributes字段
        QueryWrapper metadataQuery = select(
                METADATA_INFO_ENTITY.ID,
                METADATA_INFO_ENTITY.ATTRIBUTES,
                METADATA_INFO_ENTITY.DATA_TYPE
        ).from(METADATA_INFO_ENTITY);
        // 基础查询字段
        qw.select(
                        ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID.as("account_id"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.advertiser_name'))").as("advertiserName"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.account_name'))").as("accountName"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.businessman'))").as("businessman"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.recharge_method'))").as("rechargeMethod"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.access_situation'))").as("accessSituation"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.is_need_monitoring'))").as("isNeedMonitoring"),
                        column("meta.data_type").as("accountType"),
                        column("latest.y_month").as("yMonth"),
                        column("latest.latest_date").as("latestDate"),
                        column(l1dPerformanceCostColumn).as("yesCashCostAll"),
                        ACCOUNT_MONITOR_ENTITY.OPERATION_TAG,
                        ACCOUNT_MONITOR_ENTITY.MONTH_FIRST_SHOW_TAG,
                        ACCOUNT_MONITOR_ENTITY.SHOW_TAG,
                        ACCOUNT_MONITOR_ENTITY.IS_QIANCHUAN,
                        ACCOUNT_MONITOR_ENTITY.MONTH_CASH_COST_ALL,
                        ACCOUNT_MONITOR_ENTITY.MONTH_BIDDING_COST,
                        ACCOUNT_MONITOR_ENTITY.L1D_PERFORMANCE_COST,
                        ACCOUNT_MONITOR_ENTITY.POINT,
                        ACCOUNT_MONITOR_ENTITY.MONTH_VP_RATIO,
                        ACCOUNT_MONITOR_ENTITY.MON_SELF_COUNT,
                        ACCOUNT_MONITOR_ENTITY.MON_PROXY_COUNT,
                        ACCOUNT_MONITOR_ENTITY.MON_OTHER_COUNT,
                        ACCOUNT_MONITOR_ENTITY.YES_VP_RATIO,
                        ACCOUNT_MONITOR_ENTITY.MONTH_OPERATION_RATIO
                ).from(ACCOUNT_MONITOR_ENTITY).as("account")
                .leftJoin(latestDateQuery).as("latest").on(
                        ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID.eq(raw("latest.account_id")).and(ACCOUNT_MONITOR_ENTITY.GET_DATE.eq(raw("latest.latest_date"))))
                .leftJoin(metadataQuery).as("meta").on(
                        ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID.eq(raw("meta.id"))
                ).where("latest.y_month is not null").orderBy("latest.y_month desc");

        return qw;
    }

    public Page monthPage(cn.hutool.json.JSONObject requestParams, Page<AccountMonitorMonthVo> page) {
        QueryWrapper qw = monthQw();

        // 根据requestParams添加查询条件
        if (requestParams != null) {
            // 年月条件
            if (requestParams.containsKey("yMonth"))  {
                qw.and(column("latest.y_month").eq(requestParams.getStr("yMonth")));
            }

            // 账户ID条件
            if (requestParams.containsKey("accountId"))  {
                qw.and(ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID.like(requestParams.getLong("accountId")));
            }

            // 广告主名称条件
            if (requestParams.containsKey("advertiserName"))  {
                qw.and(column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes,  '$.advertiser_name'))")
                        .like(requestParams.getStr("advertiserName")));
            }

            // 报备标签条件
            if (requestParams.containsKey("operationTag"))  {
                qw.and(ACCOUNT_MONITOR_ENTITY.OPERATION_TAG.eq(requestParams.getStr("operationTag")));
            }

            // 当月自运营合格率
            if (requestParams.containsKey("monthOperationRatio"))  {
                qw.and(ACCOUNT_MONITOR_ENTITY.MONTH_OPERATION_RATIO.lt(requestParams.getStr("monthOperationRatio")));
            }
            // 接入情况
            if (requestParams.containsKey("accessSituation"))  {
                qw.and(column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.access_situation'))").eq(requestParams.getStr("accessSituation")));
            }

            // 是否需要监测
            if (requestParams.containsKey("isNeedMonitoring"))  {
                qw.and(column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.is_need_monitoring'))").eq(requestParams.getStr("isNeedMonitoring")));
            }

            // 昨日竞价消耗
            if (requestParams.containsKey("l1dPerformanceCost"))  {
                qw.and(column(l1dPerformanceCostColumn).gt(requestParams.getDouble("l1dPerformanceCost")));
            }

            // 昨日使用率
            if (requestParams.containsKey("yesVpRatio"))  {
                qw.and(ACCOUNT_MONITOR_ENTITY.YES_VP_RATIO.lt(requestParams.getDouble("yesVpRatio")));
            }
        }

        // 执行分页查询并映射到VO
        return mapper.paginateAs(page,  qw, AccountMonitorMonthVo.class);
    }

    public Page monthUnqualifiedPage(cn.hutool.json.JSONObject requestParams, Page<AccountMonitorMonthUnqualifiedVo> page) {
        // 获取昨日日期
        LocalDate yesterday = LocalDate.now().minusDays(1);
        // 获取昨日年月 (格式: yyyy-MM)
        String yesterdayYearMonth = yesterday.format(DateTimeFormatter.ofPattern("yyyy-MM"));
        // 获取昨日上月年月 (格式: yyyy-MM)
        String previousMonthYearMonth = yesterday.minusMonths(1).format(DateTimeFormatter.ofPattern("yyyy-MM"));

        QueryWrapper qw = new QueryWrapper();

        // 子查询1：获取每个账户每月的最后日期
        QueryWrapper latestDateQuery = select(
                ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID,
                dateFormat(ACCOUNT_MONITOR_ENTITY.GET_DATE, "%Y-%m").as("y_month"),
                max(ACCOUNT_MONITOR_ENTITY.GET_DATE).as("latest_date")
        )
                .from(ACCOUNT_MONITOR_ENTITY)
                .groupBy(
                        ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID,
                        dateFormat(ACCOUNT_MONITOR_ENTITY.GET_DATE, "%Y-%m")
                );

        // 子查询2：获取MetadataInfo的attributes字段
        QueryWrapper metadataQuery = select(
                METADATA_INFO_ENTITY.ID,
                METADATA_INFO_ENTITY.ATTRIBUTES,
                METADATA_INFO_ENTITY.DATA_TYPE
        ).from(METADATA_INFO_ENTITY);

        // 基础查询字段
        qw.select(
                        ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID.as("account_id"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.advertiser_name'))").as("advertiserName"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.account_name'))").as("accountName"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.is_need_monitoring'))").as("isNeedMonitoring"),
                        column("latest.y_month").as("yMonth"),
                        ACCOUNT_MONITOR_ENTITY.OPERATION_TAG.as("operationTag"),
                        ACCOUNT_MONITOR_ENTITY.MONTH_VP_RATIO.as("monthVpRatio"),
                        ACCOUNT_MONITOR_ENTITY.MON_OTHER_COUNT.as("monProxyCount")
                ).from(ACCOUNT_MONITOR_ENTITY).as("account")
                .leftJoin(latestDateQuery).as("latest").on(
                        ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID.eq(raw("latest.account_id")).and(ACCOUNT_MONITOR_ENTITY.GET_DATE.eq(raw("latest.latest_date"))))
                .leftJoin(metadataQuery).as("meta").on(
                        ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID.eq(raw("meta.id"))
                );
        // 过滤条件
        qw.where("latest.y_month is not null");

        QueryWrapper qwThisMonth = qw.clone().and(column("latest.y_month").eq(yesterdayYearMonth));
        QueryWrapper qwLastMonth = qw.clone().and(column("latest.y_month").eq(previousMonthYearMonth));
        QueryWrapper qwContain = select(
                column("thisMonth.account_id").as("accountId"),
                column("thisMonth.advertiserName").as("advertiserName"),
                column("thisMonth.accountName").as("accountName"),
                column("thisMonth.yMonth").as("yMonth"),
                column("thisMonth.monthVpRatio").as("monthVpRatio"),
                column("thisMonth.operationTag").as("operationTag"),
                column("lastMonth.monthVpRatio").as("lastMonthVpRatio"),
                column("thisMonth.monProxyCount").as("unqualifiedCount")
        ).from(qwThisMonth).as("thisMonth")
                .leftJoin(qwLastMonth).as("lastMonth")
                .on(column("thisMonth.account_id").eq(column("lastMonth.account_id")))
                .and(column("thisMonth.isNeedMonitoring").eq("需要"))
                .and(column("thisMonth.operationTag").eq("自运营"));
        if (requestParams != null) {
            // 合格率条件
            if (requestParams.containsKey("monthVpRatio"))  {
                qwContain.and(column("thisMonth.monthVpRatio").lt(requestParams.getDouble("monthVpRatio")));
            }
        }

        // 执行分页查询并映射到VO
        return mapper.paginateAs(page,  qwContain, AccountMonitorMonthUnqualifiedVo.class);
    }

    public Page monthOperationRatioLowPage(cn.hutool.json.JSONObject requestParams, Page<AccountMonitorMonthOperationRatioLowVo> page) {
        // 获取昨日日期
        LocalDate yesterday = LocalDate.now().minusDays(1);
        // 获取昨日年月 (格式: yyyy-MM)
        String yesterdayYearMonth = yesterday.format(DateTimeFormatter.ofPattern("yyyy-MM"));

        QueryWrapper qw = new QueryWrapper();

        // 子查询1：获取每个账户每月的最后日期
        QueryWrapper latestDateQuery = select(
                ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID,
                dateFormat(ACCOUNT_MONITOR_ENTITY.GET_DATE, "%Y-%m").as("y_month"),
                max(ACCOUNT_MONITOR_ENTITY.GET_DATE).as("latest_date")
        )
                .from(ACCOUNT_MONITOR_ENTITY)
                .groupBy(
                        ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID,
                        dateFormat(ACCOUNT_MONITOR_ENTITY.GET_DATE, "%Y-%m")
                );

        // 子查询2：获取MetadataInfo的attributes字段
        QueryWrapper metadataQuery = select(
                METADATA_INFO_ENTITY.ID,
                METADATA_INFO_ENTITY.ATTRIBUTES,
                METADATA_INFO_ENTITY.DATA_TYPE
        ).from(METADATA_INFO_ENTITY);

        // 基础查询字段
        qw.select(
                        ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID.as("account_id"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.advertiser_name'))").as("advertiserName"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.account_name'))").as("accountName"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.access_situation'))").as("accessSituation"),
                        column("meta.data_type").as("accountType"),
                        column("latest.y_month").as("yMonth"),
                        ACCOUNT_MONITOR_ENTITY.OPERATION_TAG,
                        ACCOUNT_MONITOR_ENTITY.MONTH_CASH_COST_ALL,
                        ACCOUNT_MONITOR_ENTITY.MONTH_BIDDING_COST,
                        ACCOUNT_MONITOR_ENTITY.MONTH_OPERATION_RATIO
                ).from(ACCOUNT_MONITOR_ENTITY).as("account")
                .leftJoin(latestDateQuery).as("latest").on(
                        ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID.eq(raw("latest.account_id")).and(ACCOUNT_MONITOR_ENTITY.GET_DATE.eq(raw("latest.latest_date"))))
                .leftJoin(metadataQuery).as("meta").on(
                        ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID.eq(raw("meta.id"))
                );
        // 过滤条件
        qw.where("latest.y_month is not null");
        qw.and(column("latest.y_month").eq(yesterdayYearMonth));
        qw.and(ACCOUNT_MONITOR_ENTITY.OPERATION_TAG.eq("自运营"));
        qw.and(ACCOUNT_MONITOR_ENTITY.MONTH_OPERATION_RATIO.le("0.85"));


        // 根据requestParams添加查询条件
        if (requestParams != null) {
            // 账户ID条件
            if (requestParams.containsKey("accountId"))  {
                qw.and(ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID.like(requestParams.getLong("accountId")));
            }

            // 广告主名称条件
            if (requestParams.containsKey("advertiserName"))  {
                qw.and(column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes,  '$.advertiser_name'))")
                        .like(requestParams.getStr("advertiserName")));
            }
        }

        // 执行分页查询并映射到VO
        return mapper.paginateAs(page,  qw, AccountMonitorMonthOperationRatioLowVo.class);
    }

    public Page monthOperationTagComparePage(cn.hutool.json.JSONObject requestParams, Page<AccountMonitorTagCompareVo> page) {
        // 获取今天日期
        LocalDate today = LocalDate.now();
        // 获取上月年月 (格式: yyyy-MM)
        String lastOneMonth = today.minusMonths(1).format(DateTimeFormatter.ofPattern("yyyy-MM"));
        // 获取上上月年月 (格式: yyyy-MM)
        String lastTwoMonth = today.minusMonths(2).format(DateTimeFormatter.ofPattern("yyyy-MM"));
        // 获取上上上月年月 (格式: yyyy-MM)
        String lastThreeMonth = today.minusMonths(3).format(DateTimeFormatter.ofPattern("yyyy-MM"));

        QueryWrapper qw = new QueryWrapper();
        // 子查询1：获取每个账户每月的最后日期
        QueryWrapper latestDateQuery = select(
                ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID,
                dateFormat(ACCOUNT_MONITOR_ENTITY.GET_DATE, "%Y-%m").as("y_month"),
                max(ACCOUNT_MONITOR_ENTITY.GET_DATE).as("latest_date")
        )
                .from(ACCOUNT_MONITOR_ENTITY)
                .groupBy(
                        ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID,
                        dateFormat(ACCOUNT_MONITOR_ENTITY.GET_DATE, "%Y-%m")
                );
        // 子查询2：获取MetadataInfo的attributes字段
        QueryWrapper metadataQuery = select(
                METADATA_INFO_ENTITY.ID,
                METADATA_INFO_ENTITY.ATTRIBUTES,
                METADATA_INFO_ENTITY.DATA_TYPE
        ).from(METADATA_INFO_ENTITY);
        // 基础查询字段
        qw.select(
                        ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID.as("account_id"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.advertiser_name'))").as("advertiserName"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.account_name'))").as("accountName"),
                        column("meta.data_type").as("accountType"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.access_situation'))").as("accessSituation"),
                        column("latest.y_month").as("yMonth"),
                        ACCOUNT_MONITOR_ENTITY.OPERATION_TAG.as("operationTag"),
                        ACCOUNT_MONITOR_ENTITY.MONTH_FIRST_SHOW_TAG.as("monthFirstShowTag"),
                        ACCOUNT_MONITOR_ENTITY.SHOW_TAG.as("showTag"),
                        ACCOUNT_MONITOR_ENTITY.MONTH_CASH_COST_ALL.as("monthCashCostAll"),
                        ACCOUNT_MONITOR_ENTITY.MONTH_BIDDING_COST.as("monthBiddingCost"),
                        ACCOUNT_MONITOR_ENTITY.MONTH_OPERATION_RATIO.as("monthOperationRatio")
                ).from(ACCOUNT_MONITOR_ENTITY).as("account")
                .leftJoin(latestDateQuery).as("latest").on(
                        ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID.eq(raw("latest.account_id")).and(ACCOUNT_MONITOR_ENTITY.GET_DATE.eq(raw("latest.latest_date"))))
                .leftJoin(metadataQuery).as("meta").on(
                        ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID.eq(raw("meta.id"))
                ).where("latest.y_month is not null");
        // 过滤条件
        QueryWrapper qwOneMonth = qw.clone().and(column("latest.y_month").eq(lastOneMonth)).and(ACCOUNT_MONITOR_ENTITY.OPERATION_TAG.ne(ACCOUNT_MONITOR_ENTITY.SHOW_TAG));
        QueryWrapper qwTwoMonth = qw.clone().and(column("latest.y_month").eq(lastTwoMonth));
        QueryWrapper qwThreeMonth = qw.clone().and(column("latest.y_month").eq(lastThreeMonth));

        QueryWrapper qwContain = select(
                column("oneMonth.account_id").as("accountId"),
                column("oneMonth.advertiserName").as("advertiserName"),
                column("oneMonth.accountName").as("accountName"),
                column("oneMonth.accountType").as("accountType"),
                column("oneMonth.accessSituation").as("accessSituation"),
                column("oneMonth.yMonth").as("yMonth"),
                column("oneMonth.operationTag").as("operationTag"),
                column("oneMonth.monthFirstShowTag").as("monthFirstShowTag"),
                column("oneMonth.showTag").as("showTag"),
                column("oneMonth.monthCashCostAll").as("monthCashCostAll"),
                column("oneMonth.monthBiddingCost").as("monthBiddingCost"),
                column("oneMonth.monthOperationRatio").as("monthOperationRatio"),
                column("twoMonth.showTag").as("lastMonthShowTag"),
                column("threeMonth.showTag").as("twoMonthShowTag")
        ).from(qwOneMonth).as("oneMonth")
                .leftJoin(qwTwoMonth).as("twoMonth")
                .on(column("oneMonth.account_id").eq(column("twoMonth.account_id")))
                .leftJoin(qwThreeMonth).as("threeMonth")
                .on(column("oneMonth.account_id").eq(column("threeMonth.account_id")))
                .and(column("oneMonth.operationTag").eq("自运营"));
        if (requestParams != null) {
            // 账户ID条件
            if (requestParams.containsKey("accountId"))  {
                qwContain.and(column("oneMonth.account_id").like(requestParams.getLong("accountId")));
            }

            // 广告主名称条件
            if (requestParams.containsKey("advertiserName"))  {
                qwContain.and(column("oneMonth.advertiserName").like(requestParams.getStr("advertiserName")));
            }

            // 报备标签条件
            if (requestParams.containsKey("operationTag"))  {
                qwContain.and(column("oneMonth.operationTag").eq(requestParams.getStr("operationTag")));
            }

            // 报备标签条件
            if (requestParams.containsKey("showTag"))  {
                qwContain.and(column("oneMonth.showTag").eq(requestParams.getStr("showTag")));
            }
        }



        // 执行分页查询并映射到VO
        return mapper.paginateAs(page,  qwContain, AccountMonitorTagCompareVo.class);
    }

    public JSONObject  monthUseStat(cn.hutool.json.JSONObject  requestParams) {
        // 获取新的参数
        String timeType = requestParams.getStr("timeType");
        String startTime = requestParams.getStr("startTime");
        String endTime = requestParams.getStr("endTime");
        String companyBelong = requestParams.getStr("companyBelong");

        List<AccountUseStatDto> accountUseStatVoList;

        if ("year".equals(timeType) && startTime != null && endTime != null) {
            // 年度范围查询
            accountUseStatVoList = mapper.yearRangeTagCompareList(startTime, endTime, companyBelong);
        } else if ("month".equals(timeType) && startTime != null && endTime != null) {
            // 月度范围查询
            accountUseStatVoList = mapper.monthRangeTagCompareList(startTime, endTime, companyBelong);
        } else {
            // 兼容旧的单月/单年查询逻辑
            String yMonth = requestParams.getStr("yMonth");
            String yYear = requestParams.getStr("yYear");

            if (yMonth == null || yMonth.isBlank()) {
                // 获取今天日期
                LocalDate today = LocalDate.now();
                // 如果有年份参数，则使用该年份的上个月
                if (yYear != null && !yYear.isBlank()) {
                    // 使用指定年份的上个月
                    int year = Integer.parseInt(yYear);
                    int month = today.getMonthValue();
                    // 如果指定年份就是当前年份，则使用当前月份-1，否则使用12月
                    if (year == today.getYear()) {
                        month = today.getMonthValue() - 1;
                        if (month <= 0) {
                            month = 12;
                            year = year - 1;
                        }
                    } else {
                        month = 12;
                    }
                    String specifiedMonth = String.format("%d-%02d", year, month);
                    requestParams.set("yMonth", specifiedMonth);
                    yMonth = specifiedMonth;
                } else {
                    // 获取上月年月 (格式: yyyy-MM)
                    String lastOneMonth = today.minusMonths(1).format(DateTimeFormatter.ofPattern("yyyy-MM"));
                    requestParams.set("yMonth", lastOneMonth);
                    yMonth = lastOneMonth;
                }
            }

            if (yYear != null && !yYear.isBlank() && (yMonth == null || yMonth.isBlank() || yMonth.startsWith(yYear + "-"))) {
                // 如果是年统计模式（没有指定具体月份，或者月份属于指定年份）
                accountUseStatVoList = mapper.yearTagCompareList(yYear, companyBelong);
            } else {
                // 月统计模式
                accountUseStatVoList = mapper.monthTagCompareList(yMonth, companyBelong);
            }
        }

        // 获取 千川/AD/本地推 数组
        List<JSONObject> qianchuanOutList = useStatJson(accountUseStatVoList,"QIANCHUAN");
        List<JSONObject> adOutList = useStatJson(accountUseStatVoList,"AD");
        List<JSONObject> localOutList = useStatJson(accountUseStatVoList,"LOCAL");

        JSONObject output = new JSONObject();
        output.put("qianchuanOutList",qianchuanOutList);
        output.put("adOutList",adOutList);
        output.put("localOutList",localOutList);

        return output;
    }

    public List<JSONObject> useStatJson(List<AccountUseStatDto> accountUseStatVoList, String accountType) {
        List<JSONObject> jsonObjectList = new ArrayList<>();
        // 获取不同账户类型的数组
        List<AccountUseStatDto> dtoList = accountUseStatVoList.stream()
                .filter(use -> use.getAccountType().equals(accountType))
                .toList();

        // 获取账户申诉前/后的总消耗 (这里的 reduce 已经把所有月份/年份加起来了)
        BigDecimal frontCost = dtoList.stream()
                .filter(use -> "申诉前".equals(use.getTagCategory()))
                .map(AccountUseStatDto::getTotalMonthlyCost)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal afterCost = dtoList.stream()
                .filter(use -> "申诉后".equals(use.getTagCategory()))
                .map(AccountUseStatDto::getTotalMonthlyCost)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // 🌟 核心修复：按标签类型对多个月份/年份的数据进行分组并求和
        Map<String, BigDecimal> groupedCost = dtoList.stream()
                .collect(Collectors.groupingBy(
                        dto -> dto.getTagType() + "_" + dto.getTagCategory(),
                        Collectors.mapping(AccountUseStatDto::getTotalMonthlyCost, Collectors.reducing(BigDecimal.ZERO, BigDecimal::add))
                ));

        JSONObject cost = new JSONObject();
        JSONObject ratio = new JSONObject();
        JSONObject costAll = new JSONObject();

        // 1. 消耗列
        cost.put("title", "消耗");
        for (Map.Entry<String, BigDecimal> entry : groupedCost.entrySet()) {
            cost.put(entry.getKey(), entry.getValue());
        }

        // 2. 占比列
        ratio.put("accountType", accountType);
        ratio.put("title", "占比");
        for (Map.Entry<String, BigDecimal> entry : groupedCost.entrySet()) {
            String key = entry.getKey();
            BigDecimal totalMonthlyCost = entry.getValue();

            // 判断分母应该用申诉前还是申诉后
            BigDecimal divisor = key.endsWith("申诉前") ? frontCost : afterCost;

            // 防止除以0
            if (divisor.compareTo(BigDecimal.ZERO) == 0) {
                ratio.put(key, BigDecimal.ZERO);
            } else {
                // 使用divide方法进行除法运算，设置精度和舍入模式
                BigDecimal result = totalMonthlyCost.divide(divisor, 4, RoundingMode.HALF_UP);
                ratio.put(key, result);
            }
        }

        // 3. 总消耗列
        costAll.put("title", "总消耗");
        if ("LOCAL".equals(accountType)) {
            costAll.put("自运营_申诉前", frontCost);
        } else {
            costAll.put("非收量_申诉前", frontCost);
        }

        jsonObjectList.add(cost);
        jsonObjectList.add(ratio);
        jsonObjectList.add(costAll);
        return jsonObjectList;
    }

    public void pushUseRateForFeiShu() throws Exception {
        // 获取今天是否是 工作日/补班日
        RestTemplate restTemplate = new RestTemplate();
        // 获取今天日期
        LocalDate today = LocalDate.now();
        String apiUrl = "http://timor.tech/api/holiday/info/" + today;

        JSONObject response = restTemplate.getForObject(apiUrl,  JSONObject.class);
        JSONObject type = response.getJSONObject("type");
        int isWorkDay = (int) type.get("type");
        // 如果今天是休息日则不推送
        if (isWorkDay == 1 || isWorkDay == 2){
            return;
        }
        // 获取本月推送数据
        // 本月月份
        cn.hutool.json.JSONObject  requestParams = new cn.hutool.json.JSONObject();
        String yMonth = requestParams.getStr("yMonth");

        if (yMonth == null || yMonth.isBlank())  {
            // 获取本月年月 (格式: yyyy-MM)
            String month = today.format(DateTimeFormatter.ofPattern("yyyy-MM"));
            requestParams.set("yMonth",  month);
        }
        requestParams.set("accessSituation",  "已接");
        requestParams.set("operationTag",  "自运营");
        requestParams.set("isNeedMonitoring",  "需要");
        requestParams.set("l1dPerformanceCost",  0); //昨日消耗大于0
        requestParams.set("yesVpRatio",  0.8); // 昨日使用率小于0.8

        // 获取广告主映射（名称 -> PolicyVo）
        Map<String, PolicyVo> advMap = policyService.getAdvertiser().stream()
                .collect(Collectors.toMap(
                        PolicyVo::getAdvertiserName,
                        v -> v,
                        (a, b) -> a
                ));

        List<AccountMonitorMonthVo> voList = monthPage(requestParams, new Page<>(1, 9999)).getRecords();

        List<PushUseRateForFeiShuDto> useRateList = new ArrayList<>();
        // 复用日期与格式器
        DecimalFormat df = new DecimalFormat("0.##%");
        // 账户类型转换映射表
        Map<String, String> typeMap = Map.of(
                "QIANCHUAN", "千川",
                "LOCAL", "本地推"
        );

        for (AccountMonitorMonthVo monthVo : voList) {

            PushUseRateForFeiShuDto useRate = new PushUseRateForFeiShuDto();
            useRate.setAccountId(monthVo.getAccountId());
            useRate.setAccountName(monthVo.getAccountName());
            useRate.setAdvertiserName(monthVo.getAdvertiserName());

            // 账户类型中文映射
            String accountType = typeMap.getOrDefault(monthVo.getAccountType(), monthVo.getAccountType());
            useRate.setAccountType(accountType);

            // 获取广告主信息
            PolicyVo adv = advMap.get(monthVo.getAdvertiserName());
            Long advId = (adv != null ? adv.getAdvertiserId() : null);

            // 查询返点
            double rebateValue = 0.0;
            if (advId != null) {

                cn.hutool.json.JSONObject params = new cn.hutool.json.JSONObject();
                params.set("advertiserId", advId);
                params.set("accountType", accountType);

                List<PolicyVo> pageResult = policyService.policyList(params);

                if (pageResult != null && !pageResult.isEmpty()) {
                    PolicyVo policy = pageResult.get(0);

                    List<Rebate> rebateList = policy.getNowRebate();
                    if (rebateList != null && !rebateList.isEmpty()) {

                        Rebate currentRebate = rebateList.stream()
                                .filter(r -> !today.isBefore(r.getStartDate()) &&
                                        !today.isAfter(r.getEndDate()))
                                .findFirst()
                                .orElse(null);

                        if (currentRebate != null) {
                            rebateValue = currentRebate.getRebateNum();
                        }
                    }
                }
            }

            useRate.setNowRebate(df.format(rebateValue));

            // 本月消耗
            useRate.setTotalMonthlyCost(monthVo.getMonthCashCostAll());

            // 使用率
            useRate.setYesVpRatio(df.format(monthVo.getYesVpRatio()));
            useRate.setMonthVpRatio(df.format(monthVo.getMonthVpRatio()));

            // 通知格式
            String accountNotice = String.format(
                    "【%s标签维护情况】\n[%s]\n[%s]\n使用率[%s]",
                    today.minusDays(1),
                    monthVo.getAdvertiserName(),
                    monthVo.getAccountId(),
                    useRate.getYesVpRatio()
            );
            useRate.setAccountNotice(accountNotice);

            useRateList.add(useRate);
        }

        // 构建模板变量JSON
        Map<String, Object> templateVariable = new HashMap<>();
        templateVariable.put("account_table",  useRateList);

        Map<String, Object> contentData = new HashMap<>();
        contentData.put("template_id",  "AAq9BV0qsajVr");
        contentData.put("template_version_name",  "1.0.7");
        contentData.put("template_variable",  templateVariable);

        Map<String, Object> content = new HashMap<>();
        content.put("type",  "template");
        content.put("data",  contentData);

        String contentJson = Jsons.DEFAULT.toJson(content);

        // 构建client
        Client client = FeiShuEnum.CLIENT;

        List<String> receiveIds = List.of(
                "ou_945c184bc85bab0ac67fe86831485a8f",
                "ou_1f5bc61e10f315de1cf96f53ca576281",
                "ou_c9d256739bc3e00a229ee8a59bb1fc3b"
        );
        for (String receiveId : receiveIds) {
            // 使用率巡查通知
            CreateMessageReq req = CreateMessageReq.newBuilder()
                    .receiveIdType("open_id")
                    .createMessageReqBody(CreateMessageReqBody.newBuilder()
                            .receiveId(receiveId)
                            .msgType("interactive")
                            .content(contentJson)
                            .build())
                    .build();

            // 发起请求
            CreateMessageResp resp = client.im().v1().message().create(req);
            // 处理服务端错误
            if(!resp.success()) {
                System.out.println(String.format("code:%s,msg:%s,reqId:%s, resp:%s",
                        resp.getCode(), resp.getMsg(), resp.getRequestId(), Jsons.createGSON(true, false).toJson(JsonParser.parseString(new String(resp.getRawResponse().getBody(), StandardCharsets.UTF_8)))));
                return;
            }
            // 业务数据处理
            System.out.println(Jsons.DEFAULT.toJson(resp.getData()));
        }
    }

    public void syncBiddingCost() throws Exception {
        LocalDate yesterday = LocalDate.now().minusDays(1);
        syncBiddingCost(yesterday, yesterday);
        LocalDate startDate = yesterday;
        LocalDate endDate = yesterday;
        List<JSONObject> allList = Collections.emptyList();
        if (System.currentTimeMillis() >= 0) {
            return;
        }

        // 3. 遍历处理（这里你可以直接入库）
        List<AccountMonitorEntity> dbList =
                this.list(
                        QueryWrapper.create()
                                .between(
                                        AccountMonitorEntity::getGetDate,
                                        startDate,
                                        endDate
                                )
                );
        Map<String, AccountMonitorEntity> dbMap =
                dbList.stream()
                        .collect(Collectors.toMap(
                                e -> e.getAccountId() + "_" + e.getGetDate(),
                                e -> e,
                                (a, b) -> a
                        ));

        // key: advertiserId_statDate
        Map<String, BigDecimal> costSumMap = new HashMap<>();

        for (JSONObject item : allList) {

            Long advertiserId = item.getLong("adv_id");
            String statDateStr = item.getString("attribution_date");

            if (advertiserId == null || statDateStr == null) {
                continue;
            }

            LocalDate statDate = LocalDate.parse(statDateStr);
            String key = advertiserId + "_" + statDate;

            // 千分之一分 → 元
            BigDecimal cost = Optional.ofNullable(item.getBigDecimal("no_grant_cost"))
                    .map(v -> v
                            .divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP)
                            .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                    )
                    .orElse(BigDecimal.ZERO);

            // 🔥 聚合求和
            costSumMap.merge(key, cost, BigDecimal::add);
        }

        List<AccountMonitorEntity> saveList = new ArrayList<>();

        for (Map.Entry<String, BigDecimal> entry : costSumMap.entrySet()) {

            String key = entry.getKey();
            BigDecimal totalCost = entry.getValue();

            AccountMonitorEntity entity = dbMap.get(key);

            // ⚠️ 你现在的逻辑是「必须已有记录」
            if (entity == null) {
                continue;
            }

            entity.setL1dPerformanceCost(totalCost.doubleValue());
            entity.setUpdateTime(new Date());

            saveList.add(entity);
        }
        if (saveList.size() > 0){
            updateBatch(saveList);
        }

        log.info("✅ 千川竞价消耗同步完成");
    }

    @Override
    public void syncBiddingCost(LocalDate startDate, LocalDate endDate) throws Exception {
        if (startDate == null || endDate == null) {
            LocalDate yesterday = LocalDate.now().minusDays(1);
            startDate = yesterday;
            endDate = yesterday;
        }
        if (startDate.isAfter(endDate)) {
            throw new IllegalArgumentException("startDate must be before or equal to endDate");
        }

        List<AgentTokenConfig> agentTokenConfigs = loadEnabledAgentTokenConfigs();
        if (agentTokenConfigs.isEmpty()) {
            throw new RuntimeException("未找到已启用且配置 agentId 的巨量 token，请在 token 表配置 agent_id、token_type、status");
        }

        List<JSONObject> allList = fetchAllBiddingCost(agentTokenConfigs, startDate, endDate);
        List<AccountMonitorEntity> dbList = this.list(
                QueryWrapper.create().between(AccountMonitorEntity::getGetDate, startDate, endDate)
        );
        Map<String, AccountMonitorEntity> dbMap = dbList.stream()
                .collect(Collectors.toMap(
                        e -> e.getAccountId() + "_" + e.getGetDate(),
                        e -> e,
                        (a, b) -> a
                ));

        Map<String, BigDecimal> costSumMap = new HashMap<>();
        for (JSONObject item : allList) {
            Long advertiserId = item.getLong("adv_id");
            String statDateStr = item.getString("attribution_date");
            if (advertiserId == null || statDateStr == null || statDateStr.isBlank()) {
                continue;
            }

            LocalDate statDate = LocalDate.parse(statDateStr);
            String key = advertiserId + "_" + statDate;
            BigDecimal cost = Optional.ofNullable(item.getBigDecimal("no_grant_cost"))
                    .map(v -> v.divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP)
                            .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP))
                    .orElse(BigDecimal.ZERO);
            costSumMap.merge(key, cost, BigDecimal::add);
        }

        List<AccountMonitorEntity> saveList = new ArrayList<>();
        for (Map.Entry<String, BigDecimal> entry : costSumMap.entrySet()) {
            String[] parts = entry.getKey().split("_", 2);
            Long advertiserId = toLong(parts[0]);
            LocalDate statDate = LocalDate.parse(parts[1]);

            AccountMonitorEntity entity = dbMap.get(entry.getKey());
            if (entity == null) {
                entity = buildMonitorEntityFromMetadata(advertiserId, statDate);
            }

            entity.setL1dPerformanceCost(entry.getValue().doubleValue());
            entity.setUpdateTime(new Date());
            saveList.add(entity);
        }

        if (!saveList.isEmpty()) {
            saveOrUpdateBatch(saveList, 500);
        }
        log.info("竞价消耗同步完成，区间 {} 至 {}，API返回 {} 条，落库 {} 条", startDate, endDate, allList.size(), saveList.size());
    }

    private List<JSONObject> fetchAllBiddingCost(
            List<AgentTokenConfig> agentTokenConfigs,
            LocalDate startDate,
            LocalDate endDate
    ) throws Exception {
        List<JSONObject> result = new ArrayList<>();
        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(60, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build();

        for (AgentTokenConfig config : agentTokenConfigs) {
            int page = 1;
            while (true) {
                JSONObject body = new JSONObject();
                body.put("agent_id", config.agentId());
                body.put("start_date", startDate.toString());
                body.put("end_date", endDate.toString());
                body.put("page", page);
                body.put("page_size", COST_REPORT_PAGE_SIZE);

                JSONObject filtering = new JSONObject();
                filtering.put("pricing_category", 2);
                body.put("filtering", filtering);

                Request request = new Request.Builder()
                        .url(COST_REPORT_URL)
                        .post(RequestBody.create(body.toJSONString(), MediaType.parse("application/json")))
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Access-Token", config.accessToken())
                        .build();

                try (Response response = client.newCall(request).execute()) {
                    if (!response.isSuccessful()) {
                        throw new RuntimeException("请求巨量消耗接口失败，agentId=" + config.agentId() + ", status=" + response.code());
                    }

                    String resp = response.body().string();
                    JSONObject json = JSONObject.parseObject(resp);
                    JSONObject data = json.getJSONObject("data");
                    if (data == null) {
                        throw new RuntimeException("巨量消耗接口返回 data 为空，agentId=" + config.agentId() + ", response=" + resp);
                    }

                    JSONArray list = data.getJSONArray("list");
                    if (list == null || list.isEmpty()) {
                        break;
                    }

                    for (int i = 0; i < list.size(); i++) {
                        result.add(list.getJSONObject(i));
                    }

                    JSONObject pageInfo = data.getJSONObject("page_info");
                    int total = pageInfo == null ? list.size() : pageInfo.getIntValue("total_number");
                    int totalPage = (total + COST_REPORT_PAGE_SIZE - 1) / COST_REPORT_PAGE_SIZE;
                    if (page >= totalPage) {
                        break;
                    }
                    page++;
                }
            }
            log.info("Agent {} ({}) 拉取完成", config.agentId(), config.tokenType());
        }

        return result;
    }

    private List<JSONObject> fetchAllBiddingCost(
            String accessToken,
            List<Long> agentIdList,
            LocalDate startDate,
            LocalDate endDate
    ) throws Exception {

        List<JSONObject> result = new ArrayList<>();

        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(60, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build();

        for (Long agentId : agentIdList) {

            int page = 1;
            int pageSize = 100;

            if (agentId == 1696270386395213L){
                TokenEntity token = tokenService.list(
                        new QueryWrapper().create().eq(TokenEntity::getTokenType, "qianchuan")
                ).stream().findFirst().orElse(null);

                if (token == null) {
                    throw new RuntimeException("❌ 未找到 qianchuan-access-token");
                }
                accessToken = token.getAccessToken();
            }else {
                TokenEntity token = tokenService.list(
                        new QueryWrapper().create().eq(TokenEntity::getTokenType, "ad")
                ).stream().findFirst().orElse(null);

                if (token == null) {
                    throw new RuntimeException("❌ 未找到 ad-access-token");
                }
                accessToken = token.getAccessToken();
            }

            while (true) {

                JSONObject body = new JSONObject();
                body.put("agent_id", agentId);
                body.put("start_date", startDate.toString());
                body.put("end_date", endDate.toString());
                body.put("page", page);
                body.put("page_size", pageSize);

                // 千川竞价：pricing_category = 2
                JSONObject filtering = new JSONObject();
                filtering.put("pricing_category", 2);
                body.put("filtering", filtering);

                Request request = new Request.Builder()
                        .url("https://api.oceanengine.com/open_api/2/agent/adv/cost_report/list/query/")
                        .post(RequestBody.create(
                                body.toJSONString(),
                                MediaType.parse("application/json")
                        ))
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Access-Token", accessToken)
                        .build();

                try (Response response = client.newCall(request).execute()) {

                    if (!response.isSuccessful()) {
                        throw new RuntimeException("❌ 请求失败：" + response.code());
                    }

                    String resp = response.body().string();
                    JSONObject json = JSONObject.parseObject(resp);

                    JSONObject data = json.getJSONObject("data");
                    JSONArray list = data.getJSONArray("list");

                    if (list == null || list.isEmpty()) {
                        break;
                    }

                    for (int i = 0; i < list.size(); i++) {
                        result.add(list.getJSONObject(i));
                    }

                    JSONObject pageInfo = data.getJSONObject("page_info");
                    int total = pageInfo.getInteger("total_number");
                    int totalPage = (total + pageSize - 1) / pageSize;

                    if (page >= totalPage) {
                        break;
                    }

                    page++;
                }
            }

            log.info("✔ Agent {} 拉取完成", agentId);
        }

        return result;
    }

    private List<AgentTokenConfig> loadEnabledAgentTokenConfigs() {
        LocalDateTime now = LocalDateTime.now();
        return tokenService.list().stream()
                .filter(token -> token.getAgentId() != null)
                .filter(token -> token.getStatus() == null || token.getStatus() == 1)
                .filter(token -> token.getAccessToken() != null && !token.getAccessToken().isBlank())
                .filter(token -> token.getAccessTokenExpires() == null || token.getAccessTokenExpires().isAfter(now))
                .map(token -> new AgentTokenConfig(
                        token.getAgentId(),
                        normalizeTokenType(token.getTokenType()),
                        token.getAccessToken()
                ))
                .filter(config -> config.tokenType() != null)
                .toList();
    }

    private String normalizeTokenType(String tokenType) {
        if (tokenType == null) return null;
        String normalized = tokenType.trim().toUpperCase(Locale.ROOT).replace("-", "_");
        if ("AD".equals(normalized)) return "AD";
        if ("QIANCHUAN".equals(normalized) || "QC".equals(normalized)) return "QIANCHUAN";
        return null;
    }

    private AccountMonitorEntity buildMonitorEntityFromMetadata(Long advertiserId, LocalDate statDate) {
        AccountMonitorEntity entity = new AccountMonitorEntity();
        entity.setAccountId(advertiserId);
        entity.setGetDate(statDate);

        MetadataInfoEntity metadata = metadataInfoService.getById(advertiserId);
        if (metadata == null) {
            return entity;
        }

        JSONObject attrs = metadata.getAttributes() == null ? new JSONObject() : metadata.getAttributes();
        entity.setFirstClass(firstAttr(attrs, "first_industry_name", "firstIndustry", "first_class"));
        entity.setSecondClass(firstAttr(attrs, "second_industry_name", "secondIndustry", "second_class"));
        entity.setOperationTag(firstAttr(attrs, "operation_tag", "operationTag", "client_label"));
        entity.setMonthFirstShowTag(firstAttr(attrs, "monthFirstShowTag", "month_first_show_tag"));
        entity.setShowTag(firstAttr(attrs, "showTag", "show_tag"));

        String dataType = metadata.getDataType();
        if ("QIANCHUAN".equalsIgnoreCase(dataType) || "千川".equals(dataType)) {
            entity.setIsQianchuan(1);
        } else {
            entity.setIsQianchuan(0);
        }
        return entity;
    }

    private String firstAttr(JSONObject attrs, String... keys) {
        for (String key : keys) {
            String value = attrs.getString(key);
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private Long toLong(Object value) {
        if (value == null || value.toString().isBlank()) return null;
        return Convert.toLong(value, null);
    }

    private String toStr(Object value) {
        if (value == null) return null;
        String str = Convert.toStr(value, null);
        return str == null || str.isBlank() ? null : str;
    }

    private Double toDouble(Object value, Double defaultValue) {
        if (value == null || value.toString().isBlank()) return defaultValue;
        return Convert.toDouble(value, defaultValue);
    }

    private Double toDoubleOrNull(Object value) {
        return toDouble(value, null);
    }

    private BigDecimal toBigDecimal(Object value, BigDecimal defaultValue) {
        if (value == null || value.toString().isBlank()) return defaultValue;
        try {
            return new BigDecimal(value.toString());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private record AgentTokenConfig(Long agentId, String tokenType, String accessToken) {}

}
