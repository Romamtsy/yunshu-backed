package com.cool.modules.xhs.service;

import com.cool.core.base.BaseService;
import com.cool.modules.xhs.dto.XhsBatchPolicyApplyDTO;
import com.cool.modules.xhs.entity.PoliceEntity;
import com.cool.modules.xhs.entity.XhsApprovalLogEntity;
import com.cool.modules.policy.vo.BatchPolicyDiffPreviewVO;

public interface XhsApprovalLogService extends BaseService<XhsApprovalLogEntity> {

    /**
     * 发起策略审批
     * @param operationType 操作类型：ADD/UPDATE/DELETE
     * @param policyId      原有数据ID（新增时可为null）
     * @param newData       要更新或新增的实体数据（删除时可为null）
     * @param applyReason   申请理由
     * @return 飞书审批实例ID
     */
    String submitPolicyApproval(String operationType, Long policyId, PoliceEntity newData, String applyReason);

    /**
     * 批量提交政策变更审批（购物车模式）
     * 将多条变更聚合为一条飞书审批实例，共享同一个 feishuInstanceId
     * @param batchDto 包含 applyReason 和 changes 列表
     * @return 飞书审批实例ID
     */
    String submitBatchPolicyApproval(XhsBatchPolicyApplyDTO batchDto);

    /**
     * 棰勮鎵归噺鏀跨瓥鍙樻洿宸紓锛屼笉鍐欏叆瀹℃壒鏃ュ織锛屼笉鍙戣捣椋炰功瀹℃壒
     * @param batchDto 鎵归噺鎿嶄綔鏁版嵁
     * @return 缁撴瀯鍖栫殑澧炲垹鏀?Diff 棰勮
     */
    BatchPolicyDiffPreviewVO previewBatchPolicyApproval(XhsBatchPolicyApplyDTO batchDto);

    /**
     * 处理飞书审批回调结果
     * @param instanceCode 飞书审批实例ID
     * @param isApproved   是否通过
     * @param rejectReason 驳回原因
     */
    void processFeishuCallback(String instanceCode, boolean isApproved, String rejectReason);
}
