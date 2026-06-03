package com.cool.modules.xhs.entity;

import com.cool.core.base.BaseEntity;
import com.cool.core.mybatis.handler.Fastjson2TypeHandler;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "xhs_approval_log", comment = "小红书审批记录表")
public class XhsApprovalLogEntity extends BaseEntity<XhsApprovalLogEntity> {

    @ColumnDefine(comment = "关联的政策表ID(新增时为空)")
    private Long policyId;

    @ColumnDefine(comment = "操作类型: ADD-新增, UPDATE-修改, DELETE-删除", length = 32, notNull = true)
    private String operationType;

    // 绑定小红书实体类 PoliceEntity
    @ColumnDefine(comment = "修改前的原始数据", type = "LONGTEXT")
    @Column(typeHandler = Fastjson2TypeHandler.class)
    private PoliceEntity beforeContent;

    @ColumnDefine(comment = "修改后的目标数据", type = "LONGTEXT")
    @Column(typeHandler = Fastjson2TypeHandler.class)
    private PoliceEntity afterContent;

    @ColumnDefine(comment = "飞书审批实例ID", length = 128)
    private String feishuInstanceId;

    @ColumnDefine(comment = "审批状态: PENDING-审批中, APPROVED-已通过待执行, REJECTED-已驳回, EXECUTED-已执行完成, FAILED-执行失败", length = 32, notNull = true)
    private String approvalStatus;

    @ColumnDefine(comment = "申请人ID")
    private Long applicantId;

    @ColumnDefine(comment = "申请理由", length = 512)
    private String applyReason;

    @ColumnDefine(comment = "飞书驳回原因", length = 512)
    private String rejectReason;

}
