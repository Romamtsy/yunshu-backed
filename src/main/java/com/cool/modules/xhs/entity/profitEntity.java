package com.cool.modules.xhs.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * 小红书 - 利润表（双月汇总）
 */
@Getter
@Setter
@Table(value = "xhs_profit", comment = "小红书-利润表")
public class profitEntity extends BaseEntity<profitEntity> {

    @ColumnDefine(comment = "双月周期")
    private String bimonthPeriod;

    @ColumnDefine(comment = "真实吐点金额", type = "DECIMAL(15,2)")
    private BigDecimal realOutPointRate;

    @ColumnDefine(comment = "实际拿点金额", type = "DECIMAL(15,2)")
    private BigDecimal realPointAmount;

    @ColumnDefine(comment = "预估拿点金额", type = "DECIMAL(15,2)")
    private BigDecimal estimatePointAmount;

    @ColumnDefine(comment = "利润", type = "DECIMAL(15,2)")
    private BigDecimal bimonthProfit;


    /**
     * 双月消耗（账期口径，不区分真实 / 预估）
     */
    @ColumnDefine(comment = "双月消耗", type = "DECIMAL(15,2)")
    private BigDecimal bimonthConsume;


}
