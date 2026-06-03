package com.cool.modules.riskcontrol.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "risk_score_info", comment = "风控/预审素材")
public class RiskScoreInfoEntity extends BaseEntity<RiskScoreInfoEntity> {

    @ColumnDefine(comment = "数据类型")
    private String dataType;

    @ColumnDefine(comment = "广告主账户名称")
    private String accountName;

    @ColumnDefine(comment = "广告主名称")
    private String advertiserName;

    @ColumnDefine(comment = "累计积分")
    private Long score;

    @ColumnDefine(comment = "违规类型")
    private String violationType;

    @ColumnDefine(comment = "违规情况")
    private String violationState;

    @ColumnDefine(comment = "巡审状态 0-待申诉,1-待考试,2-待审查",defaultValue = "2")
    private Integer reviewType;

    @ColumnDefine(comment = "AM状态 0-未审核,1-已处理(已通知),2-已处理(已反馈)",defaultValue = "0")
    private Integer amType;

    @ColumnDefine(comment = "附件",length = 2048)
    private String file;

}
