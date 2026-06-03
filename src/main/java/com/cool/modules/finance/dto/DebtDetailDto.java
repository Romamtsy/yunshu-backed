package com.cool.modules.finance.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "欠款明细（按集团汇总）")
public class DebtDetailDto {

    /* =======================
     * 汇总维度
     * ======================= */

    @Schema(description = "集团名称（用户名）")
    private String groupName;


    /* =======================
     * 汇总金额项（SUM）
     * ======================= */

    @Schema(description = "电子币客户充值（求和，元）")
    private BigDecimal electronicRechargeSum;

    @Schema(description = "电子币客户退款（求和，元）")
    private BigDecimal electronicRefundSum;

    @Schema(description = "应收金额（求和，元）")
    private BigDecimal receivableAmountSum;

    @Schema(description = "打款金额（求和，元）")
    private BigDecimal payAmountSum;
}
