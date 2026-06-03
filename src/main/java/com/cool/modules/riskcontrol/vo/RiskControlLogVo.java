package com.cool.modules.riskcontrol.vo;

import cn.hutool.json.JSONObject;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Date;
import java.util.List;

@Data
@Schema(description = "风控/预审日志底表数据-展示")
public class RiskControlLogVo {

    @Schema(description = "附件")
    private Date createTime;

    @Schema(description = "状态")
    private String type;

    @Schema(description = "建议")
    private String advice;

}
