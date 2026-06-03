package com.cool.modules.policy.dto;

import com.cool.modules.policy.entity.PolQuWeiEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

/**
 * 政策管理_趣为 审批申请 DTO
 * 继承业务实体，专门用于接收前端带有“申请理由”的审批表单
 */
@Getter
@Setter
@Schema(description = "政策审批申请传输对象")
public class PolicyApplyDTO extends PolQuWeiEntity {

    @Schema(description = "申请理由", requiredMode = Schema.RequiredMode.REQUIRED)
    private String applyReason;

}