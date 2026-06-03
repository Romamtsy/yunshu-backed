package com.cool.modules.account.vo;

import com.cool.core.base.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "客户账户-不合格")
public class AccountMonitorMonthUnqualifiedVo extends BaseEntity<AccountMonitorMonthUnqualifiedVo> {

    @Schema(description = "广告主名称")
    private String advertiserName;

    @Schema(description = "账户ID")
    private Long accountId;

    @Schema(description = "账户名称")
    private String accountName;

    @Schema(description = "报备标签")
    private String operationTag;

    @Schema(description = "当月使用率")
    private Double monthVpRatio;

    @Schema(description = "不合格次数")
    private Double unqualifiedCount;

    @Schema(description = "上月使用率")
    private Double lastMonthVpRatio;
}
