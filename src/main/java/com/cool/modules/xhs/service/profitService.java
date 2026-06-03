package com.cool.modules.xhs.service;

import com.cool.core.base.BaseService;
import com.cool.modules.xhs.entity.profitEntity;

import java.math.BigDecimal;
import java.util.Map;
import java.util.List;

/**
 * 小红书-利润表
 */
public interface profitService extends BaseService<profitEntity> {

    /**
     * 重建双月利润表（离线 / 准离线）
     */
    void buildProfit();

    /**
     * 利润汇总 KPI
     */
    Map<String, BigDecimal> summary();

    /**
     * 利润汇总 KPI（金额 + 使用的双月周期说明）
     *
     * 返回结构示例：
     * {
     *   actual:   { takeAmount, giveAmount, profitAmount, periodDesc },
     *   estimate: { takeAmount, giveAmount, profitAmount, periodDesc },
     *   total:    { takeAmount, giveAmount, profitAmount, periodDesc }
     * }
     */
    Map<String, Object> summaryWithPeriod();

    /**
     * 双月任务达成情况（看板用）
     * twoMonth / current / target / rate
     */
    List<Map<String, Object>> bimonthTaskProgress();

    /**
     * 双月任务达成明细（广告主维度 + 节奏预警）
     *
     * 返回结构示例：
     * {
     *   dataDate: "2025-01-17",
     *   daysLeft: 14,
     *   list: [
     *     {
     *       advertiser,
     *       consume,
     *       forecastConsume,
     *       forecastRate,
     *       daysTotal,
     *       daysElapsed,
     *       daysLeft
     *     }
     *   ]
     * }
     */
    Map<String, Object> bimonthTaskDetail(String bimonthPeriod);

    /**
     * 消耗排行榜
     * @param type bimonth / week
     */
    List<Map<String, Object>> consumeRank(String type);

    /**
     * 双月消耗结构（看板用）
     *
     * 返回结构示例：
     * {
     *   bimonthPeriod: "2025年01月-02月",
     *   level: [...],
     *   type: [...],
     *   self: [...],
     *   selfLevel: [...]
     * }
     */
    Map<String, Object> consumeStructure();

}
