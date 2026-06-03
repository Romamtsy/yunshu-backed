package com.cool.modules.x2.vo;

import com.cool.core.base.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 有效客户留存监测表
 */
@Data
@Schema(description = "有效客户留存监测表")
public class EffectiveRetentionVo {

    @Schema(description = "客户主体名称")
    private String brandCompanyName;

    @Schema(description = "当前双月")
    private String currentTwoMonth;

    @Schema(description = "当前双月总消耗")
    private BigDecimal currentAmount;

    @Schema(description = "当前双月聚光总消耗")
    private BigDecimal currentJuGuangAmount;

    @Schema(description = "上一双月")
    private String lastTwoMonth;

    @Schema(description = "上一双月总消耗")
    private BigDecimal lastAmount;

    @Schema(description = "上双月聚光总消耗")
    private BigDecimal lastJuGuangAmount;

    @Schema(description = "行业类别")
    private String industry;

    @Schema(description = "是否满足有效留存（满足/不满足）")
    private String isRetained;
}
