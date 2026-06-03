package com.cool.modules.account.vo;

import com.cool.core.base.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "客户账户-自运营率低")
public class AccountMonitorMonthOperationRatioLowVo extends BaseEntity<AccountMonitorMonthOperationRatioLowVo> {

    @Schema(description = "账户ID")
    private Long accountId;

    @Schema(description = "广告主名称")
    private String advertiserName;

    @Schema(description = "账户名称")
    private String accountName;

    @Schema(description = "接入情况")
    private String accessSituation;

    @Schema(description = "账户类型")
    private String accountType;

    @Schema(description = "年月")
    private String yMonth;

    @Schema(description = "报备标签")
    private String operationTag;

    @Schema(description = "当月总消耗")
    private Double monthCashCostAll;

    @Schema(description = "当月竞价消耗")
    private Double monthBiddingCost;

    @Schema(description = "当月自运营合格率")
    private Double monthOperationRatio;

}
