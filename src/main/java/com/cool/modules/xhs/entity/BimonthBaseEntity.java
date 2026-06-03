package com.cool.modules.xhs.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * 小红书-双月基础明细基表（由 TargetDetail + 流转名单 + 新开名单 聚合生成）
 */
@Getter
@Setter
@Table(value = "xhs_bimonth_base", comment = "小红书-双月基础明细基表")
public class BimonthBaseEntity extends BaseEntity<BimonthBaseEntity> {

    @ColumnDefine(comment = "客户主体名称")
    private String brandCompanyName;

    @ColumnDefine(comment = "子账号ID")
    private String virtualSellerId;

    @ColumnDefine(comment = "投放平台")
    private String platform;

    @ColumnDefine(comment = "专业号一级行业")
    private String firstAdIndustryName;

    @ColumnDefine(comment = "专业号二级行业")
    private String secondAdIndustryName;

    @ColumnDefine(comment = "子账号名称")
    private String virtualSellerName;

    @ColumnDefine(comment = "竞价现金消耗汇总", type = "DECIMAL(15,2)")
    private BigDecimal jjCashAmount;

    @ColumnDefine(comment = "主体消耗汇总", type = "DECIMAL(15,2)")
    private BigDecimal companyCostAll;

    @ColumnDefine(comment = "层级（例如 18w- / 18-60w / 60w+）")
    private String levelType;

    @ColumnDefine(comment = "是否流转（0否 1是）")
    private String isFlow;

    @ColumnDefine(comment = "是否计入任务完成率（0否 1是）")
    private String isTask;

    @ColumnDefine(comment = "是否纳入新开核算（0否 1是）")
    private String isNewOpen;

    @ColumnDefine(comment = "所属双月，例如 2025_m9_10")
    private String cycle;

    @ColumnDefine(comment = "标签")
    private String tag;
}
