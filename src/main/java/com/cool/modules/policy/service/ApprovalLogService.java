package com.cool.modules.policy.service;

import com.cool.core.base.BaseService;
import com.cool.modules.policy.dto.QuWeiBatchPolicyApplyDTO;
import com.cool.modules.policy.entity.ApprovalLogEntity;
import com.cool.modules.policy.entity.PolQuWeiEntity;
import com.cool.modules.policy.vo.BatchPolicyDiffPreviewVO;

public interface ApprovalLogService extends BaseService<ApprovalLogEntity> {

    /**
     * 提交政策审批
     * 🌟 修改：将 void 改为 String，用于返回飞书单号给前端
     */
    String submitPolicyApproval(String operationType, Long policyId, PolQuWeiEntity newData, String applyReason);

    /**
     * 批量提交政策变更审批（购物车模式）
     * 将多条变更聚合为一条飞书审批实例，共享同一个 feishuInstanceId
     * @param batchDto 包含 applyReason 和 changes 列表
     * @return 飞书审批实例ID，或 "NO_APPROVAL_REQUIRED"（admin 特权直通）
     */
    String submitBatchPolicyApproval(QuWeiBatchPolicyApplyDTO batchDto);

    /**
     * 棰勮鎵归噺鏀跨瓥鍙樻洿宸紓锛屼笉鍐欏叆瀹℃壒鏃ュ織锛屼笉鍙戣捣椋炰功瀹℃壒
     */
    BatchPolicyDiffPreviewVO previewBatchPolicyApproval(QuWeiBatchPolicyApplyDTO batchDto);

    /**
     * 处理飞书审批回调结果
     */
    void processFeishuCallback(String instanceCode, boolean isApproved, String rejectReason);
}
