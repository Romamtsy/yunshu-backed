package com.cool.modules.tiktok.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;



@Getter
@Setter
@Table(value = "tiktok_ark_cost_detail", comment = "巨量方舟消耗明细数据")
public class ArkCostEntity extends BaseEntity<ArkCostEntity> {

    @ColumnDefine(comment = "日期")
    private String pDate;

    @ColumnDefine(comment = "代理商名称")
    private String agentName;

    @ColumnDefine(comment = "代理商 ID")
    private String agentId;

    @ColumnDefine(comment = "代理商账户")
    private String agentAccount;

    @ColumnDefine(comment = "客户名称")
    private String customerName;

    @ColumnDefine(comment = "广告主id")
    private String advertiserId;

    @ColumnDefine(comment = "账户类型")
    private String accountType;

    @ColumnDefine(comment = "系统计算标签")
    private String systemTag;

    @ColumnDefine(comment = "预结算标签")
    private String preSettlementTag;

    @ColumnDefine(comment = "报备标签")
    private String reportTag;

    @ColumnDefine(comment = "综合报备标签")
    private String comprehensiveReportTag;

    @ColumnDefine(comment = "特殊报备记录")
    private String specialReportRecord;

    @ColumnDefine(comment = "一级行业")
    private String firstIndustry;

    @ColumnDefine(comment = "二级行业")
    private String secondIndustry;

    @ColumnDefine(comment = "代理商优化师姓名")
    private String optimizerName;

    @ColumnDefine(comment = "代理商优化师 id")
    private String optimizerId;

    @ColumnDefine(type = "DECIMAL(18,2)", comment = "总消耗")
    private Double totalCost;

}