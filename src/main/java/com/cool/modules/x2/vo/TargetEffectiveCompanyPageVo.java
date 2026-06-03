package com.cool.modules.x2.vo;

import com.cool.core.base.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 有效客户数监测多维表
 */
@Data
@Schema(description = "有效客户数监测多维表")
public class TargetEffectiveCompanyPageVo extends BaseEntity<TargetEffectiveCompanyPageVo> {

    @Schema(description = "客户主体名称")
    private String brandCompanyName;

    @Schema(description = "客户主体双月总消耗")
    private BigDecimal companyCostAll;

    @Schema(description = "是否为有效客户")
    private int isEffectiveCompany;

    @Schema(description = "所属行业")
    private String industry;

    @Schema(description = "所属双月")
    private String doubleMonth;

}
