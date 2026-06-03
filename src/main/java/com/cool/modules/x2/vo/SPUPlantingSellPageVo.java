package com.cool.modules.x2.vo;

import com.cool.core.base.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 电商-种销双投监测多维表
 */
@Data
@Schema(description = "电商-种销双投监测多维表")
public class SPUPlantingSellPageVo extends BaseEntity<SPUPlantingSellPageVo> {

    @Schema(description = "SPU 名称")
    private String spuName;

    @Schema(description = "SPU ID")
    private String spuId;

    @Schema(description = "子账号ID")
    private String virtualSellerId;

    @Schema(description = "子账号名称")
    private String virtualSellerName;

    @Schema(description = "客户主体名称")
    private String brandCompanyName;

    @Schema(description = "双月竞价种草总消耗")
    private BigDecimal seedingCashAll;

    @Schema(description = "双月闭环电商总消耗")
    private BigDecimal closedArkCashAll;

    @Schema(description = "种草累计总额（全周期）")
    private BigDecimal seedingCashCostAll;

    @Schema(description = "闭环电商累计总额（全周期）")
    private BigDecimal closedArkCashCostAll;

    @Schema(description = "是否满足种销双投")
    private Integer isPlantingSell;

    @Schema(description = "行业类别")
    private String industry;

    @Schema(description = "双月")
    private String doubleMonth;
}
