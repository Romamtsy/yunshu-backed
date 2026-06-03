package com.cool.modules.policy.service;

import cn.hutool.json.JSONArray;

/**
 * 飞书 API 交互服务
 */
public interface FeishuService {

    /**
     * 发起飞书审批实例
     * @param feishuUserId 发起人的飞书成员ID
     * @param approvalCode 飞书审批定义码（不同业务模块使用不同的Code）
     * @param widgetId 审批表单组件ID
     * @param content 填入审批表单的内容
     * @return 飞书实例ID (instance_code)
     */
    String createApprovalInstance(String feishuUserId, String approvalCode, String widgetId, String content);

    /**
     * 发起飞书审批实例，支持明细表等复杂表单结构
     * @param feishuUserId 发起人的飞书成员ID
     * @param approvalCode 飞书审批定义码
     * @param formValues 飞书 form 数组
     * @return 飞书实例ID (instance_code)
     */
    String createApprovalInstance(String feishuUserId, String approvalCode, JSONArray formValues);


    /**
     * 查询飞书审批实例的当前状态
     * @param instanceCode 飞书实例ID
     * @return 状态字符串 (如: PENDING, APPROVED, REJECTED)
     */
    String getApprovalInstanceStatus(String instanceCode);


}
