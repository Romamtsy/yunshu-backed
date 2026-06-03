package com.cool.modules.x2.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "总表")
public class X2DashboardMetricVo {

    /** 指标编码（内部唯一标识） */
    private String metricCode;

    /** 模块名称，如：种草-SPU消耗占比 */
    private String moduleName;

    /** 指标说明，如：双月绑定SPU的消费品行业非电商竞价消耗 */
    private String metricName;

    /** 所属双月，例如：2025年11月-12月 */
    private String doubleMonth;

    /** 当前值 */
    private BigDecimal value;

    /** 分母/对比值（如果有） */
    private BigDecimal baseValue;

    /** 备注 */
    private String remark;

}
