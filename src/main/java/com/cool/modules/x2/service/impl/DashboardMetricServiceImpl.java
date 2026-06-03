package com.cool.modules.x2.service.impl;

import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.x2.entity.DashboardMetricEntity;
import com.cool.modules.x2.mapper.SPUDetailMapper;
import com.cool.modules.x2.mapper.TargetDetailMapper;
import com.cool.modules.x2.mapper.DashboardMetricMapper;
import com.cool.modules.x2.service.SPUDetailService;
import com.cool.modules.x2.service.TargetDetailService;
import com.cool.modules.x2.service.DashboardMetricService;
import com.cool.modules.x2.vo.*;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.cool.modules.x2.entity.table.SPUDetailEntityTableDef.SPUDETAIL_ENTITY;
import static com.cool.modules.x2.entity.table.TargetDetailEntityTableDef.TARGET_DETAIL_ENTITY;
import static com.mybatisflex.core.query.QueryMethods.sum;

/**
 * 小红书x2-总表
 */
@Service
public class DashboardMetricServiceImpl extends BaseServiceImpl<DashboardMetricMapper, DashboardMetricEntity> implements DashboardMetricService {


    private SPUDetailMapper sPUDetailMapper;
    private TargetDetailMapper targetDetailMapper;
    private SPUDetailService sPUDetailService;
    private TargetDetailService targetDetailService;

    public DashboardMetricServiceImpl(SPUDetailMapper sPUDetailMapper, TargetDetailMapper targetDetailMapper
            , SPUDetailService sPUDetailService, TargetDetailService targetDetailService) {
        this.sPUDetailMapper = sPUDetailMapper;
        this.targetDetailMapper = targetDetailMapper;
        this.sPUDetailService = sPUDetailService;
        this.targetDetailService = targetDetailService;
    }

    public List<DashboardMetricEntity> overview(String doubleMonth) {
        List<DashboardMetricEntity> list = new ArrayList<>();


        String lastDoubleMonth = calcLastDoubleMonth(doubleMonth);

        // ============ 一、种草 - 消费品 ============

        // 1. 双月绑定 SPU 的消费品行业非电商竞价消耗
        list.add(metric(
                "SEEDING_SPUS_CPG_NON_ECOM",
                "种草-SPU消耗占比",
                "双月绑定 SPU 的消费品行业非电商竞价消耗",
                doubleMonth,
                calcSpuBindNonEcomCost("消费品", doubleMonth),
                null
        ));

        // 2. 双月消费品行业非电商竞价消耗
        BigDecimal cpgNonEcomTotal = calcNonEcomJjCostFromTarget("消费品", "聚光", doubleMonth);
        list.add(metric(
                "TARGET_CPG_NON_ECOM",
                "种草-SPU消耗占比",
                "双月消费品行业非电商竞价消耗",
                doubleMonth,
                cpgNonEcomTotal,
                null
        ));

        // 3. 双月双投 SPU 的消费品行业非电商竞价消耗
        list.add(metric(
                "SEEDING_DOUBLE_SPU_CPG_NON_ECOM",
                "种草-双投SPU消耗占比",
                "双月双投 SPU 的消费品行业非电商竞价消耗",
                doubleMonth,
                calcDoubleMeetSpuNonEcomCost("消费品", doubleMonth),
                null
        ));

        // 4. （同 2，作为双投消耗占比的分母）
        list.add(metric(
                "TARGET_CPG_NON_ECOM_FOR_DOUBLE_SPU",
                "种草-双投SPU消耗占比",
                "双月消费品行业非电商竞价消耗",
                doubleMonth,
                cpgNonEcomTotal,
                null
        ));

        // ============ 二、消费品 - 有效客户留存（非电商） ============

        // 5. 上双月总消耗≥18 万且本双月总消耗≥18 万的消费品非电商消耗客户数
        long cpgRetentionBoth = countRetentionClients("消费品", doubleMonth,"聚光");
        list.add(metric(
                "CPG_RETAIN_BOTH_180K",
                "种草-有效客户留存率",
                "上双月总消耗≥18 万且本双月总消耗≥18 万的消费品非电商消耗客户数",
                doubleMonth,
                BigDecimal.valueOf(cpgRetentionBoth),
                null
        ));

        // 6. 上双月总消耗≥18 万的消费品非电商消耗客户数
        long cpgRetentionLast = countRetentionClientsLastOnly("消费品", doubleMonth,"聚光");
        list.add(metric(
                "CPG_LAST_180K",
                "种草-有效客户留存率",
                "上双月总消耗≥18 万的消费品非电商消耗客户数",
                doubleMonth,
                BigDecimal.valueOf(cpgRetentionLast),
                null
        ));

        // ============ 三、电商 - 种销双投 ============

        // 7. 本双月种销双投 SPU 数量
        long plantSellSpuThis = countPlantingSellSpu(doubleMonth, true);
        list.add(metric(
                "ECOM_PLANT_SELL_SPU_THIS",
                "电商-种销双投SPU数增量",
                "本双月种销双投 SPU 数量",
                doubleMonth,
                BigDecimal.valueOf(plantSellSpuThis),
                null
        ));

        // 8. 上双月种销双投 SPU 数量
        long plantSellSpuLast = countPlantingSellSpu(lastDoubleMonth, true);
        list.add(metric(
                "ECOM_PLANT_SELL_SPU_LAST",
                "电商-种销双投SPU数增量",
                "上双月种销双投 SPU 数量",
                doubleMonth,
                BigDecimal.valueOf(plantSellSpuLast),
                null
        ));

        // 9. 本双月种销双投 SPU 的竞价闭环电商消耗
        BigDecimal plantSellClosedThis = sumPlantingSellClosedCost(doubleMonth, true);
        list.add(metric(
                "ECOM_PLANT_SELL_CLOSED_THIS",
                "电商-种销双投SPU闭环消耗占比",
                "本双月种销双投 SPU 的竞价闭环电商消耗",
                doubleMonth,
                plantSellClosedThis,
                null
        ));

        // 10. 代理绑定 SPU 的竞价闭环电商总消耗（不限定是否双投）
        BigDecimal plantSellClosedAll = sumPlantingSellClosedCost(doubleMonth, false);
        list.add(metric(
                "ECOM_ALL_SPU_CLOSED",
                "电商-种销双投SPU闭环消耗占比",
                "代理绑定 SPU 的竞价闭环电商总消耗",
                doubleMonth,
                plantSellClosedAll,
                null
        ));

        // ============ 四、电商 - 直播 ============

        // 11. 推广计划营销诉求为「直播推广」的消费品行业竞价消耗
        BigDecimal liveCpgJj = sumLiveCost("消费品", doubleMonth, "直播推广");
        list.add(metric(
                "ECOM_LIVE_CPG_JJ",
                "电商-直播消耗占比",
                "推广计划营销诉求为「直播推广」的消费品行业竞价消耗",
                doubleMonth,
                liveCpgJj,
                null
        ));

        // 12. 消费品行业竞价电商消耗
        BigDecimal liveCpgAll = sumLiveCost("消费品", doubleMonth,"竞价消耗");
        list.add(metric(
                "ECOM_LIVE_CPG_ALL",
                "电商-直播消耗占比",
                "消费品行业竞价电商消耗",
                doubleMonth,
                liveCpgAll,
                null
        ));

        // ============ 五、线索类 - 有效客户留存 + 日均 + 种草 ============

        // 13. 上双月总消耗≥18 万且本双月总消耗≥18 万的线索类客户数
        long clueRetentionBoth = countRetentionClients("线索类", doubleMonth,"全部");
        list.add(metric(
                "CLUE_RETAIN_BOTH_180K",
                "线索-有效客户留存率",
                "上双月总消耗≥18 万且本双月总消耗≥18 万的线索类客户数",
                doubleMonth,
                BigDecimal.valueOf(clueRetentionBoth),
                null
        ));

        // 14. 上双月总消耗≥18 万的线索类客户数
        long clueRetentionLast = countRetentionClientsLastOnly("线索类", doubleMonth,"全部");
        list.add(metric(
                "CLUE_LAST_180K",
                "线索-有效客户留存率",
                "上双月总消耗≥18 万的线索类客户数",
                doubleMonth,
                BigDecimal.valueOf(clueRetentionLast),
                null
        ));

        // 15. 本双月有效日均线索类客户数
        BigDecimal clueDailyThis = calcEffectiveDailyClient("线索类", doubleMonth,true);
        list.add(metric(
                "CLUE_DAILY_EFFECTIVE_THIS",
                "线索-有效日均客户数增量",
                "本双月有效日均线索类客户数",
                doubleMonth,
                clueDailyThis,
                null
        ));

        // 16. 上双月日均线索类客户数
        BigDecimal clueDailyLast = calcEffectiveDailyClient("线索类", lastDoubleMonth,false);
        list.add(metric(
                "CLUE_DAILY_EFFECTIVE_LAST",
                "线索-有效日均客户数增量",
                "上双月日均线索类客户数",
                doubleMonth,
                clueDailyLast,
                null
        ));

        // 17. 双月绑定 SPU 的线索类竞价消耗
        BigDecimal clueSpuBindCost = calcSpuClueCashCost("线索类", doubleMonth);
        list.add(metric(
                "CLUE_SPU_BIND_NON_ECOM",
                "线索-SPU消耗占比",
                "双月绑定 SPU 的线索类竞价消耗",
                doubleMonth,
                clueSpuBindCost,
                null
        ));

        // 18. 双月线索类竞价总消耗
        BigDecimal clueTotalNonEcom = calcNonEcomJjCostFromTarget("线索类", "否", doubleMonth);
        list.add(metric(
                "CLUE_TOTAL_NON_ECOM",
                "线索-SPU消耗占比",
                "双月线索类竞价总消耗",
                doubleMonth,
                clueTotalNonEcom,
                null
        ));

        // ============ 六、互联网 - 有效客户留存 + 日均 + 种草 ============

        // 19. 上双月总消耗≥18 万且本双月总消耗≥18 万的互联网客户数
        long netRetentionBoth = countRetentionClients("互联网", doubleMonth,"全部");
        list.add(metric(
                "NET_RETAIN_BOTH_180K",
                "互联网-有效客户留存率",
                "上双月总消耗≥18 万且本双月总消耗≥18 万的互联网客户数",
                doubleMonth,
                BigDecimal.valueOf(netRetentionBoth),
                null
        ));

        // 20. 上双月总消耗≥18 万的互联网客户数
        long netRetentionLast = countRetentionClientsLastOnly("互联网", doubleMonth,"全部");
        list.add(metric(
                "NET_LAST_180K",
                "互联网-有效客户留存率",
                "上双月总消耗≥18 万的互联网客户数",
                doubleMonth,
                BigDecimal.valueOf(netRetentionLast),
                null
        ));

        // 21. 本双月有效日均互联网客户数
        BigDecimal netDailyThis = calcEffectiveDailyClient("互联网", doubleMonth,true);
        list.add(metric(
                "NET_DAILY_EFFECTIVE_THIS",
                "互联网-有效日均客户数增量",
                "本双月有效日均互联网客户数",
                doubleMonth,
                netDailyThis,
                null
        ));

        // 22. 上双月日均互联网客户数
        BigDecimal netDailyLast = calcEffectiveDailyClient("互联网", lastDoubleMonth,false);
        list.add(metric(
                "NET_DAILY_EFFECTIVE_LAST",
                "互联网-有效日均客户数增量",
                "上双月日均互联网客户数",
                doubleMonth,
                netDailyLast,
                null
        ));

        // 23. 双月绑定 SPU 的互联网竞价消耗
        BigDecimal netSpuBindCost = calcSpuClueCashCost("互联网", doubleMonth);
        list.add(metric(
                "NET_SPU_BIND_NON_ECOM",
                "互联网-SPU消耗占比",
                "双月绑定 SPU 的互联网竞价消耗",
                doubleMonth,
                netSpuBindCost,
                null
        ));

        // 24. 双月互联网竞价总消耗
        BigDecimal netTotalNonEcom = calcNonEcomJjCostFromTarget("互联网", "否", doubleMonth);
        list.add(metric(
                "NET_TOTAL_NON_ECOM",
                "互联网-SPU消耗占比",
                "双月互联网竞价总消耗",
                doubleMonth,
                netTotalNonEcom,
                null
        ));
        List<DashboardMetricEntity> existing = list(
                new QueryWrapper()
                        .eq(DashboardMetricEntity::getDoubleMonth, doubleMonth)
        );

        if (!existing.isEmpty()) {

            // 用 map 加速更新
            Map<String, DashboardMetricEntity> oldMap = existing.stream()
                    .collect(Collectors.toMap(DashboardMetricEntity::getMetricCode, x -> x));

            for (DashboardMetricEntity newOne : list) {
                DashboardMetricEntity old = oldMap.get(newOne.getMetricCode());
                if (old != null) {
                    // 继承原ID，执行更新
                    newOne.setId(old.getId());
                    newOne.setActualValue(old.getActualValue());
                    newOne.setRanking(old.getRanking());
                    update(newOne);
                } else {
                    // 新指标（未来扩展）→ 插入
                    save(newOne);
                }
            }

        } else {
            // 本双月从未生成 → 全量插入
            saveBatch(list);
        }


        return list;
    }

    // ======================================================
    //           指标组装 & 工具方法
    // ======================================================

    private DashboardMetricEntity metric(String code,
                                         String module,
                                         String name,
                                         String doubleMonth,
                                         BigDecimal value,
                                         BigDecimal base) {
        DashboardMetricEntity vo = new DashboardMetricEntity();
        vo.setMetricCode(code);
        vo.setModuleName(module);
        vo.setMetricName(name);
        vo.setDoubleMonth(doubleMonth);
        vo.setValue(value == null ? BigDecimal.ZERO : value);
        vo.setBaseValue(base);
        return vo;
    }

    /**
     * 计算上一双月字符串：例如 2025年11月-12月 -> 2025年9月-10月
     * 注意：这里是示例实现，你可以根据自己双月格式改写。
     */
    private String calcLastDoubleMonth(String doubleMonth) {
        try {
            String yearStr = doubleMonth.substring(0, doubleMonth.indexOf("年"));
            String afterYear = doubleMonth.substring(doubleMonth.indexOf("年") + 1);
            String startMonthStr = afterYear.substring(0, afterYear.indexOf("月"));
            int year = Integer.parseInt(yearStr);
            int startMonth = Integer.parseInt(startMonthStr);
            int lastStart = startMonth - 2;
            if (lastStart <= 0) {
                lastStart += 12;
                year -= 1;
            }
            int lastEnd = lastStart + 1;
            return year + "年" + lastStart + "月-" + lastEnd + "月";
        } catch (Exception e) {
            // 解析失败时，直接返回原值，避免抛异常
            return doubleMonth;
        }
    }

    // ======================================================
    //           以下为每个指标对应的私有计算方法
    //           当前均为占位实现 + 对应 Excel 公式注释
    // ======================================================

    /**
     * 双月绑定 SPU 的某行业非电商竞价消耗
     *
     * Excel:
     *  双月绑定 SPU 的消费品行业非电商竞价消耗
     *  =SUMIFS('基础数据源（spu种草分析）'!L:L,
     *          '基础数据源（spu种草分析）'!X:X,E2,
     *          '基础数据源（spu种草分析）'!AE:AE,"消费品")
     *
     * 建议实现方式：
     *  - 从 xhs_spu_detail 里按 two_month = doubleMonth, industry = 行业，汇总 rtb_cash_cost 或 rtb_cash_cost_all。
     */
    private BigDecimal calcSpuBindNonEcomCost(String industry, String doubleMonth) {
        QueryWrapper qw = new QueryWrapper()
                .select(sum(SPUDETAIL_ENTITY.SEEDING_CASH_COST))
                .from(SPUDETAIL_ENTITY)
                .where(SPUDETAIL_ENTITY.INDUSTRY.eq(industry)
                        .and(SPUDETAIL_ENTITY.TWO_MONTH.eq(doubleMonth)));
        BigDecimal val = sPUDetailMapper.selectOneByQueryAs(qw, BigDecimal.class);
        return val != null ? val : BigDecimal.ZERO;
    }

    /**
     * 双月绑定 SPU 的某行业非电商线索类消耗
     *
     * Excel:
     *  双月绑定 SPU 的消费品行业非电商竞价消耗
     *  =SUMIFS('基础数据源（spu种草分析）'!L:L,
     *          '基础数据源（spu种草分析）'!X:X,E2,
     *          '基础数据源（spu种草分析）'!AE:AE,"消费品")
     *
     * 建议实现方式：
     *  - 从 xhs_spu_detail 里按 two_month = doubleMonth, industry = 行业，汇总 rtb_cash_cost 或 rtb_cash_cost_all。
     */
    private BigDecimal calcSpuClueCashCost(String industry, String doubleMonth) {
        QueryWrapper qw = new QueryWrapper()
                .select(sum(SPUDETAIL_ENTITY.CLUE_CASH_COST))
                .from(SPUDETAIL_ENTITY)
                .where(SPUDETAIL_ENTITY.INDUSTRY.eq(industry)
                        .and(SPUDETAIL_ENTITY.TWO_MONTH.eq(doubleMonth)));
        BigDecimal val = sPUDetailMapper.selectOneByQueryAs(qw, BigDecimal.class);
        return val != null ? val : BigDecimal.ZERO;
    }


    /**
     * 双月某行业非电商竞价消耗（来自自主分析工具）
     *
     * Excel:
     *  双月消费品行业非电商竞价消耗
     *  =SUMIFS('基础数据源（自主分析工具）'!F:F,
     *          '基础数据源（自主分析工具）'!G:G,E2,
     *          '基础数据源（自主分析工具）'!E:E,"聚光",
     *          '基础数据源（自主分析工具）'!K:K,"消费品")
     *
     * 建议实现方式：
     *  - 从 xhs_target_detail 里按 two_month, platform, industry 汇总 jj_cash_amount。
     */
    private BigDecimal calcNonEcomJjCostFromTarget(String industry, String platform, String doubleMonth) {
        QueryWrapper qw = new QueryWrapper()
                .select(sum(TARGET_DETAIL_ENTITY.JJ_CASH_AMOUNT))
                .from(TARGET_DETAIL_ENTITY)
                .where(TARGET_DETAIL_ENTITY.INDUSTRY.eq(industry)
                        .and(TARGET_DETAIL_ENTITY.TWO_MONTH.eq(doubleMonth)));

        if (platform.equals("聚光")){
            qw.and(TARGET_DETAIL_ENTITY.PLATFORM.eq(platform));
        }
        BigDecimal val = targetDetailMapper.selectOneByQueryAs(qw, BigDecimal.class);
        return val != null ? val : BigDecimal.ZERO;
    }

    /**
     * 双月双投 SPU 的某行业非电商竞价消耗
     *
     * Excel:
     *  双月双投 SPU 的消费品行业非电商竞价消耗
     *  =SUMIFS('种草-双投spu多维表监测'!G:G,
     *          '种草-双投spu多维表监测'!L:L,"满足",
     *          '种草-双投spu多维表监测'!I:I,E4)
     *
     *
     * 建议实现方式：
     *  - 从 xhs_spu_detail（或对应多维表）中筛选 is_double_meet_spu = 1, industry=行业, two_month=doubleMonth，汇总 rtb_cash_cost_all。
     */
    private BigDecimal calcDoubleMeetSpuNonEcomCost(String industry, String doubleMonth) {
        JSONObject requestParams = new JSONObject();
        requestParams.put("industry", industry);
        requestParams.put("doubleMonth", doubleMonth);
        requestParams.put("isDoubleInvest", 1);
        Page<SPUDoubleMeetSpuPageVo> page = sPUDetailService.SPUDoubleMeetSpuPage(requestParams,new Page<>(1, 9999));
        BigDecimal total = BigDecimal.ZERO;
        if (page != null && page.getRecords() != null) {
            for (SPUDoubleMeetSpuPageVo vo : page.getRecords()) {
                if (vo.getRtbCashCostAll() != null) {
                    total = total.add(vo.getSeedingCashCostAll());
                }
            }
        }
        return total;
    }

    /**
     * 统计「上双月总消耗≥18 万且本双月总消耗≥18 万」的某行业客户数
     *
     * Excel:
     *  上双月总消耗≥18 万且本双月总消耗≥18 万的消费品非电商消耗客户数
     *  =COUNTIFS(有效客户留存监测多维表!F:F,"消费品",
     *            有效客户留存监测多维表!G:G,"满足",
     *            有效客户留存监测多维表!B:B,E6)
     *
     * 建议实现方式：
     *  - 使用你已有的「有效客户留存监测表」查询 EffectiveRetentionVo 列表，
     *  - 在 Java 里 filter: industry=指定行业 && currentTwoMonth=doubleMonth && isRetained="满足"。
     */
    private long countRetentionClients(String industry, String doubleMonth,String juGuangCost) {
        JSONObject requestParams = new JSONObject();
        requestParams.put("industry", industry);
        requestParams.put("doubleMonth", doubleMonth);
        requestParams.put("isRetained", "满足");
        requestParams.put("juGuangCost", juGuangCost);
        // 全量分页
        Page<EffectiveRetentionVo> page =
                targetDetailService.retentionPage(requestParams, new Page<>(1, 99999));
        return page.getRecords().size();
    }

    /**
     * 统计「上双月总消耗≥18 万」的某行业客户数
     *
     * Excel:
     *  上双月总消耗≥18 万的消费品非电商消耗客户数
     *  =COUNTIFS(有效客户留存监测多维表!F:F,"消费品",
     *            有效客户留存监测多维表!B:B,E7)
     *
     * 建议实现方式：
     *  - 通过 calcLastDoubleMonth(doubleMonth) 得到上一双月 lastDoubleMonth，
     *  - 在 EffectiveRetentionVo 列表中 filter: industry=指定行业 && currentTwoMonth=lastDoubleMonth。
     */
    private long countRetentionClientsLastOnly(String industry, String doubleMonth,String juGuangCost) {
        JSONObject requestParams = new JSONObject();
        requestParams.put("industry", industry);
        requestParams.put("doubleMonth", doubleMonth);
        requestParams.put("juGuangCost", juGuangCost);
        // 全量分页
        Page<EffectiveRetentionVo> page =
                targetDetailService.retentionPage(requestParams, new Page<>(1, 99999));
        return page.getRecords().size();
    }

    /**
     * 统计某双月种销双投 SPU 数量
     *
     * Excel:
     *  本双月种销双投 SPU 数量
     *  =COUNTIFS('电商-种销双投监测多维表'!J:J,"满足",
     *            '电商-种销双投监测多维表'!L:L,E8)
     *
     * 建议实现方式：
     *  - 从电商-种销双投监测多维表或 xhs_spu_detail 中筛选 is_planting_sell=1 && two_month=doubleMonth；
     *  - 按 SPU 维度去重计数。
     *
     * @param onlyPlantingSell true 表示只统计 is_planting_sell=1，false 表示不限定（用在总闭环电商消耗计算中）
     */
    private long countPlantingSellSpu(String doubleMonth, boolean onlyPlantingSell) {
        JSONObject requestParams = new JSONObject();
        requestParams.put("doubleMonth", doubleMonth);
        requestParams.put("isPlantingSell", 1);
        // 全量分页
        Page<SPUPlantingSellPageVo> page =
                sPUDetailService.plantingSellPage(requestParams, new Page<>(1, 99999));
        return page.getRecords().size();
    }

    /**
     * 汇总某双月种销双投 SPU / 全部 SPU 的竞价闭环电商消耗
     *
     * Excel:
     *  本双月种销双投 SPU 的竞价闭环电商消耗
     *  =SUMIFS('电商-种销双投监测多维表'!G:G,
     *          '电商-种销双投监测多维表'!J:J,"满足",
     *          '电商-种销双投监测多维表'!L:L,E10)
     *
     *  代理绑定 SPU 的竞价闭环电商总消耗
     *  =SUMIFS('电商-种销双投监测多维表'!G:G,
     *          '电商-种销双投监测多维表'!L:L,E11)
     */
    private BigDecimal sumPlantingSellClosedCost(String doubleMonth, boolean onlyPlantingSell) {
        JSONObject requestParams = new JSONObject();
        requestParams.put("doubleMonth", doubleMonth);
        if(onlyPlantingSell){
            requestParams.put("isPlantingSell", 1);
        }
        // 全量分页
        Page<SPUPlantingSellPageVo> page =
                sPUDetailService.plantingSellPage(requestParams, new Page<>(1, 99999));
        BigDecimal total = BigDecimal.ZERO;

        // 汇总闭环电商金额（G 列 → closedArkCashAll 字段）
        if (page != null && page.getRecords() != null) {
            for (SPUPlantingSellPageVo vo : page.getRecords()) {
                if (vo == null) continue;
                if (vo.getClosedArkCashAll() != null) {
                    total = total.add(vo.getClosedArkCashAll());
                }
            }
        }
        return total;
    }

    /**
     * 「直播推广」消费品行业竞价消耗
     *
     * Excel:
     *  推广计划营销诉求为「直播推广」的消费品行业竞价消耗
     *  =SUMIFS('电商-直播消耗监测多维表'!J:J,
     *          '电商-直播消耗监测多维表'!E:E,E12)
     *
     * 建议实现方式：
     *  - 取你“电商-直播消耗监测多维表”对应的数据源，
     *  - 按 doubleMonth + industry="消费品" + marketing_goal="直播推广" 汇总竞价消耗（或直播流水）。
     */
    private BigDecimal sumLiveCost(String industry, String doubleMonth, String marketingGoal) {
        JSONObject requestParams = new JSONObject();
        requestParams.put("doubleMonth", doubleMonth);
        // 全量分页
        Page<TargetLiveCostPageVo> page =
                targetDetailService.liveCostPage(requestParams, new Page<>(1, 99999));
        BigDecimal total = BigDecimal.ZERO;
        if (page != null && page.getRecords() != null) {

            for (TargetLiveCostPageVo vo : page.getRecords()) {

                if (vo == null) continue;
                if (marketingGoal.equals("竞价消耗")){
                    total = total.add(vo.getTotalJjCashAmount());
                }else {
                    total = total.add(vo.getTotalAllIncome());
                }
            }
        }

        return total;
    }

    /**
     * 有效日均客户数（线索类 / 互联网皆用此方法）
     *
     * Excel 示例（线索类）：
     * =COUNTIFS(有效客户数监测多维表新!C:C,"是",
     *           有效客户数监测多维表新!F:F,双月,
     *           有效客户数监测多维表新!D:D,"线索类") / 61
     *
     * 逻辑：
     *  - industry = 行业
     *  - doubleMonth = 指定双月
     *  - isValidAmount = 1（有效消耗）
     */
    private BigDecimal calcEffectiveDailyClient(String industry, String doubleMonth, Boolean isValidAmount) {

        JSONObject requestParams = new JSONObject();
        requestParams.put("industry", industry);
        requestParams.put("doubleMonth", doubleMonth);
        requestParams.put("isValidAmount", 1);

        // 查询全量
        Page<TargetJjAmountPageVo> page =
                targetDetailService.TargetJjAmountPage(requestParams, new Page<>(1, 99999));

        int count = page.getRecords() == null ? 0 : page.getRecords().size();

        // 61 天双月固定
        BigDecimal days = new BigDecimal("61");

        // return count / 61（保留两位小数，可根据需要调整）
        return new BigDecimal(count).divide(days, 4, RoundingMode.HALF_UP);
    }

    @Override
    public void updateOne(DashboardMetricEntity dto) {

        List<DashboardMetricEntity> list = list(
                new QueryWrapper().create()
                        .eq(DashboardMetricEntity::getModuleName, dto.getModuleName())
                        .eq(DashboardMetricEntity::getDoubleMonth,dto.getDoubleMonth())
        );

        if (list == null) {
            throw new RuntimeException("未找到对应指标：" + dto.getMetricCode());
        }
        list.forEach(exist->{
            exist.setActualValue(dto.getActualValue());
            exist.setRanking(dto.getRanking());
        });

        updateBatch(list);
    }

}