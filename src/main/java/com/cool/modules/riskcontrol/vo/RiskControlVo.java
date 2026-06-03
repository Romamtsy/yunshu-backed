package com.cool.modules.riskcontrol.vo;

import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseEntity;
import com.cool.core.mybatis.handler.Fastjson2TypeHandler;
import com.cool.core.mybatis.handler.JacksonTypeHandler;
import com.cool.modules.policy.entity.util.Rebate;
import com.cool.modules.riskcontrol.entity.RiskControlLogEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Column;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.File;
import java.nio.file.Files;
import java.util.Date;
import java.util.List;

@Data
@Schema(description = "风控/预审底表数据-展示")
public class RiskControlVo {
    @Schema(description = "id")
    private String id;

    @Schema(description = "数据类型")
    private String dataType;

    @Schema(description = "广告主名称")
    private String advertiserName;

    @Schema(description = "账户ID")
    private Long accountId;

    @Schema(description = "账户名称")
    private String accountName;

    @Schema(description = "账户类型")
    private String accountType;

    @Schema(description = "计划ID")
    private Long planId;

    @Schema(description = "计划名称")
    private String planName;

    @Schema(description = "计划创建时间")
    private String planCreateTime;

    @Schema(description = "营销目标")
    private String marketingTarget;

    @Schema(description = "上传人")
    private String uploadBy;

    @Schema(description = "素材名称")
    private String materialName;

    @Schema(description = "素材类型")
    private String materialType;

    @Schema(description = "视频id")
    private String videoId;

    @Schema(description = "素材状态")
    private String materialOptStatus;

    @Schema(description = "素材创建时间")
    private String createTime;

    @Schema(description = "素材id")
    private String materialId;

    @Schema(description = "审核ID")
    private String reviewId;

    @Schema(description = "审核结果")
    private String reviewResult;

    @Schema(description = "审核建议")
    private String reviewAdvise;

    @Schema(description = "巡审状态")
    private Integer reviewType;

    @Schema(description = "AM状态")
    private Integer amType;

    @Schema(description = "附件")
    private String file;

    @Schema(description = "素材违规信息")
    private String violationInfo;

    @Schema(description = "备注信息")
    private String remark;

    @Schema(description = "客户反馈信息")
    private String cusBackInfo;

    @Schema(description = "历史数据")
    private int historyData;

    @Schema(description = "日志详情")
    private String logDetail;

}
