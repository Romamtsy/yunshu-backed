package com.cool.modules.riskcontrol.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "risk_control_log", comment = "风控/预审日志")
public class RiskControlLogEntity extends BaseEntity<RiskControlLogEntity> {

    @ColumnDefine(comment = "素材id")
    private Long materialId;

    @ColumnDefine(comment = "账户id", notNull = true)
    private Long accountId;

    @ColumnDefine(comment = "视频id", notNull = true)
    private String videoId;

    @ColumnDefine(comment = "计划id")
    private Long planId;

    @ColumnDefine(comment = "审核结果")
    private String type;

    @ColumnDefine(comment = "审核建议",length = 2048)
    private String advice;

    @ColumnDefine(comment = "审核素材id")
    private Long infoId;

}
