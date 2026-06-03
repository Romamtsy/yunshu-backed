package com.cool.modules.x2.vo;

import com.cool.core.base.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 种草-双投spu多维表监测
 */
@Data
@Schema(description = "种草-双投spu多维表监测")
public class SPUDoubleMeetSpuPageVo extends BaseEntity<SPUDoubleMeetSpuPageVo> {

    @Schema(description = "所属双月")
    private String doubleMonth;

    @Schema(description = "SPU 名称")
    private String spuName;

    @Schema(description = "SPU ID")
    private String spuId;

    @Schema(description = "子账号ID")
    private String virtualSellerId;

    @Schema(description = "子账号名称")
    private String virtualSellerName;

    @Schema(description = "竞价现金总消耗")
    private BigDecimal rtbCashCostAll;

    @Schema(description = "种草现金总消耗")
    private BigDecimal seedingCashCostAll;

    @Schema(description = "闭环电商现金总消耗")
    private BigDecimal closedArkCashCostAll;

    @Schema(description = "单SPU蒲公英总消耗")
    private BigDecimal pgyTotalCost;

    @Schema(description = "单SPU双月总消耗")
    private BigDecimal doubleMonthTotalCost;

    @Schema(description = "是否满足双投SPU（1 满足 / 0 不满足）")
    private String isDoubleInvest;

    @Schema(description = "行业类别（由行业匹配表自动匹配）")
    private String industryCategory;

}
