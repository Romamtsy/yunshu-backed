package com.cool.modules.policy.entity;

import com.cool.core.base.BaseEntity;
import com.cool.core.mybatis.handler.Fastjson2TypeHandler;
import com.cool.modules.policy.entity.util.AdvancePayment;
import com.cool.modules.policy.entity.util.Rebate;
import com.cool.modules.xhs.entity.util.XhsAdvancePayment;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@Table(value = "policy", comment = "政策管理")
public class PolicyEntity extends BaseEntity<PolicyEntity> {

    @ColumnDefine(comment = "广告主id", notNull = true)
    private Long advertiserId;

    @ColumnDefine(comment = "账户类型")
    private String accountType;

    @ColumnDefine(comment = "默认返点")
    private Double defaultRebate;

    @ColumnDefine(comment = "现有返点", length=1024)
    @Column(typeHandler = Fastjson2TypeHandler.class)  // 自定义类型处理器
    private List<Rebate> nowRebate;

    @ColumnDefine(comment = "现有返点-A", length=1024)
    @Column(typeHandler = Fastjson2TypeHandler.class)  // 自定义类型处理器
    private List<Rebate> nowRebateA;

    @ColumnDefine(comment = "现有返点-B", length=1024)
    @Column(typeHandler = Fastjson2TypeHandler.class)  // 自定义类型处理器
    private List<Rebate> nowRebateB;

    @ColumnDefine(comment = "垫付款类型", type = "LONGTEXT")
    @Column(typeHandler = Fastjson2TypeHandler.class)
    private List<AdvancePayment> advancePayment;

    @ColumnDefine(comment = "是否长期 0-否,1-是",defaultValue = "1")
    private Integer isLongTime;

    @ColumnDefine(comment = "备注")
    private String remark;

}
