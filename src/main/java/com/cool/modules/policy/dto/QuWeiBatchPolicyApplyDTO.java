package com.cool.modules.policy.dto;

import com.cool.modules.policy.entity.PolQuWeiEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 趣为-政策批量审批申请 DTO
 * 支持增、删、改混合操作的"购物车"式批量提交
 */
@Getter
@Setter
@Schema(description = "趣为政策批量审批申请传输对象")
public class QuWeiBatchPolicyApplyDTO {

    @Schema(description = "申请理由", requiredMode = Schema.RequiredMode.REQUIRED)
    private String applyReason;

    @Schema(description = "批量操作项列表（每项包含操作类型和实体数据）")
    private List<BatchItem> items;

    /**
     * 单条操作项，包含操作类型和对应的实体数据
     */
    @Getter
    @Setter
    public static class BatchItem {

        @Schema(description = "操作类型: ADD-新增, UPDATE-修改, DELETE-删除")
        private String operationType;

        @Schema(description = "实体数据（新增/修改时必填，删除时需包含 id）")
        private PolQuWeiEntity data;
    }
}
