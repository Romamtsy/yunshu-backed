package com.cool.modules.finance.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "fin_agent_consumption", comment = "财务-代理商广告消耗")
public class AgentConsumptionEntity extends BaseEntity<AgentConsumptionEntity> {

    @ColumnDefine(comment = "平台")
    private String platform;

    @ColumnDefine(comment = "时间")
    private String dateKey;

    @ColumnDefine(comment = "转账编号")
    private String transferTargetSerial;

    @ColumnDefine(comment = "广告主ID")
    private String advertiserId;

    @ColumnDefine(comment = "客户名称")
    private String customerName;

    @ColumnDefine(type = "DECIMAL(15,2)", comment = "消耗金额")
    private Double cost;

}
