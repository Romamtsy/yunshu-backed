package com.cool.modules.x2.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 小红书代理商数据集
 */
@Getter
@Setter
@Table(value = "xhs_target_detail", comment = "小红书代理商数据集")
public class TargetDetailEntity extends BaseEntity<TargetDetailEntity> {

    @ColumnDefine(comment = "日期")
    @Schema(title = "日期", description = "格式：`yyyy-mm-dd`")
    private LocalDate dateKey;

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

    @ColumnDefine(comment = "所属行业")
    private String industry;

    @ColumnDefine(comment = "子账号名称")
    private String virtualSellerName;

    @ColumnDefine(comment = "竞价现金消耗")
    private BigDecimal jjCashAmount;

    @ColumnDefine(comment = "竞价直播推广-日常推广广告流水")
    private BigDecimal jjZbtgRctgCashIncomeAmt;

    @ColumnDefine(comment = "竞价直播推广-直播预告广告流水")
    private BigDecimal jjZbtgZbygCashIncomeAmt;

    // -----------------------------统计数据------------------------------------

    @ColumnDefine(comment = "所属双月")
    private String twoMonth;

    @ColumnDefine(comment = "客户主体双月总消耗", type = "DECIMAL(15,2)")
    private BigDecimal companyCostAll;

    @ColumnDefine(comment = "是否为有效客户")
    private int isEffectiveCompany;


}
