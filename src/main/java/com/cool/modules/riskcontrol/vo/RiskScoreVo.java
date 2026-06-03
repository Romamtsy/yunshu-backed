package com.cool.modules.riskcontrol.vo;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

@Data
@Schema(description = "风控/预审底表数据-展示")
public class RiskScoreVo{

    @Schema(description = "数据类型")
    private String dataType;

    @Schema(description = "广告主账户名称")
    private String accountName;

    @Schema(description = "广告主账户ID")
    private Long accountId;

    @Schema(description = "广告主名称")
    private String advertiserName;

    @Schema(description = "原积分")
    private Long oldScore;

    @Schema(description = "新积分")
    private Long newScore;

    @Schema(description = "违规类型")
    private String violationType;
}
