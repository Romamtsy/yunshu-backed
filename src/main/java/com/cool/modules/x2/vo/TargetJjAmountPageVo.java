package com.cool.modules.x2.vo;

import com.cool.core.base.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 有效客户数监测多维表新-新
 */
@Data
@Schema(description = "有效客户数监测多维表-新")
public class TargetJjAmountPageVo extends BaseEntity<TargetJjAmountPageVo> {

    @Schema(description = "品牌主体名称")
    private String brandCompanyName;

    @Schema(description = "行业类别")
    private String industry;

    @Schema(description = "日期")
    private String dateKey;

    @Schema(description = "所属双月")
    private String doubleMonth;

    @Schema(description = "竞价消耗")
    private BigDecimal totalJjAmount;

    @Schema(description = "是否计入有效消耗（SUM>3000）")
    private Integer isValidAmount;
}
