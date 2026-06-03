package com.cool.modules.finance.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "fin_pay_group", comment = "财务-集团打款方映射")
public class PayGroupEntity extends BaseEntity<PayGroupEntity> {

    @ColumnDefine(comment = "平台")
    private String platform;

    @ColumnDefine(comment = "所属集团")
    private String groupName;

    @ColumnDefine(comment = "打款单位")
    private String payCompany;

}
