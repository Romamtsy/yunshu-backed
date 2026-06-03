package com.cool.modules.xhs.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "xhs_flow_customer", comment = "小红书-双月流转客户名单")
public class FlowCustomerEntity extends BaseEntity<FlowCustomerEntity> {

    @ColumnDefine(comment = "客户集团名称")
    private String customerGroup;

    @ColumnDefine(comment = "是否为本双月流转客")
    private Integer isFlowCustomer;

    @ColumnDefine(comment = "流转客是否纳入-报备及新代理（1是计入任务，0是未报备不计入）")
    private Integer isIncluded;

    @ColumnDefine(comment = "所属双月")
    private String cycle;
}
