package com.cool.modules.xhs.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "xhs_Bimonthly_Postpartum", comment = "小红书-子账户操作记录表")
public class SelfEntity extends BaseEntity<SelfEntity> {


    @ColumnDefine(comment = "平台")
    private String platform;

    @ColumnDefine(comment = "子账户名称")
    private String subAccountName;

    @ColumnDefine(comment = "子账户ID")
    private String subAccountId;

    @ColumnDefine(comment = "广告主主体名称")
    private String advertiserName;

    @ColumnDefine(comment = "操作人")
    private String operator;

    @ColumnDefine(comment = "操作时间")
    private String operateTime;

    @ColumnDefine(comment = "操作类型")
    private String operateType;

    @ColumnDefine(comment = "操作对象内容")
    private String operateObject;

    @ColumnDefine(comment = "IP地址")
    private String ip;

}
