package com.cool.modules.xhs.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 小红书-真实吐点结果表
 *
 * 说明：
 * 1. 本表为【结算结果表】，不存储任何计算过程
 * 2. 吐点计算逻辑在服务层完成后写入本表
 * 3. rebateDetailJson 仅用于展示说明，不参与任何计算
 */

@Getter
@Setter
@Table(value = "xhs_tu_amount", comment = "小红书-真实吐点")
public class TuAmountEntity extends BaseEntity<TuAmountEntity> {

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

    @ColumnDefine(comment = "消耗", type = "DECIMAL(15,2)")
    private BigDecimal cost;

    @ColumnDefine(comment = "吐点构成说明（JSON，仅用于展示，不参与任何计算）", type = "LONGTEXT")
    private String rebateDetailJson;

    @ColumnDefine(comment = "吐点金额", type = "DECIMAL(15,2)")
    private BigDecimal  rebateAmount;


    @ColumnDefine(comment = "双月返点金额", type = "DECIMAL(15,2)")
    private BigDecimal biMonthRebateAmount;

    @ColumnDefine(comment = "总和金额", type = "DECIMAL(15,2)")
    private BigDecimal totalAmount;




}
