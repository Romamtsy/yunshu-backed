package com.cool.modules.x2.vo;

import com.cool.core.base.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 电商-直播消耗监测多维表
 */
@Data
@Schema(description = "电商-直播消耗监测多维表")
public class TargetLiveCostPageVo extends BaseEntity<TargetLiveCostPageVo> {

    @Schema(description = "子账号名称")
    private String virtualSellerName;

    @Schema(description = "子账号ID")
    private String virtualSellerId;

    @Schema(description = "投放平台")
    private String platform;

    @Schema(description = "竞价现金消耗（合计）")
    private BigDecimal totalJjCashAmount;

    @Schema(description = "所属双月")
    private String doubleMonth;

    @Schema(description = "客户主体名称")
    private String brandCompanyName;

    @Schema(description = "行业类别")
    private String industry;

    @Schema(description = "竞价直播-日常推广广告流水")
    private BigDecimal totalRctgCashIncome;

    @Schema(description = "竞价直播-直播预告广告流水")
    private BigDecimal totalZbygCashIncome;

    @Schema(description = "直播总流水（rctg+zbyg）")
    private BigDecimal totalAllIncome;
}
