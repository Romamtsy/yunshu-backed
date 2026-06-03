package com.cool.modules.account.dto;

import com.cool.core.base.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "客户账户-月度/年度")
public class AccountUseStatDto extends BaseEntity<AccountUseStatDto> {

    @Schema(description = "账户类型")
    private String accountType;

    @Schema(description = "年月")
    private String yMonth;

    @Schema(description = "年份（用于年度统计）")
    private String yYear;

    @Schema(description = "标签类型")
    private String tagType;

    @Schema(description = "申诉前后")
    private String tagCategory;

    @Schema(description = "消耗")
    private BigDecimal totalMonthlyCost;

}