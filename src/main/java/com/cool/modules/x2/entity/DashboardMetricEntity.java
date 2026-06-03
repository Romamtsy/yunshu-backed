package com.cool.modules.x2.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * X2 总表看板指标实体
 */
@Getter
@Setter
@Table(value = "xhs_dashboard_metric", comment = "X2看板-总表指标")
public class DashboardMetricEntity extends BaseEntity<DashboardMetricEntity> {

    @ColumnDefine(comment = "指标编码（唯一标识）", type = "VARCHAR(100)")
    @Schema(description = "指标编码（内部唯一标识）")
    private String metricCode;

    @ColumnDefine(comment = "模块名称", type = "VARCHAR(255)")
    @Schema(description = "模块名称，如：种草-SPU消耗占比")
    private String moduleName;

    @ColumnDefine(comment = "指标名称说明", type = "VARCHAR(500)")
    @Schema(description = "指标说明，如：双月绑定SPU的消费品行业非电商竞价消耗")
    private String metricName;

    @ColumnDefine(comment = "所属双月", type = "VARCHAR(50)")
    @Schema(description = "所属双月，例如：2025年11月-12月")
    private String doubleMonth;

    @ColumnDefine(comment = "当前值", type = "DECIMAL(18,4)")
    @Schema(description = "当前指标值")
    private BigDecimal value;

    @ColumnDefine(comment = "分母/对比值（可选）", type = "DECIMAL(18,4)")
    @Schema(description = "对比值或分母，如：消费品竞价总消耗")
    private BigDecimal baseValue;

    @ColumnDefine(comment = "当前实际达成值")
    @Schema(description = "当前实际达成值")
    private String actualValue;

    @ColumnDefine(comment = "排名")
    @Schema(description = "排名")
    private Integer ranking;

    @ColumnDefine(comment = "备注", type = "VARCHAR(500)")
    @Schema(description = "备注信息，如计算方法说明")
    private String remark;
}
