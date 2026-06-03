package com.cool.modules.xhs.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "xhs_User", comment = "小红书-客户信息表")
public class UserEntity extends BaseEntity<UserEntity> {

    @ColumnDefine(comment = "子账户ID")
    private String virtualSellerId;

    @ColumnDefine(comment = "子账户名称")
    private String virtualSellerName;

    @ColumnDefine(comment = "子账号状态")
    private String virtualSellerStatus;

    @ColumnDefine(comment = "广告主")
    private String brandUserId;

    @ColumnDefine(comment = "广告主账户名称")
    private String brandUserName;

    @ColumnDefine(comment = "广告主账号类型")
    private String brandType;

    @ColumnDefine(comment = "广告主账号状态")
    private String brandStatus;

    @ColumnDefine(comment = "广告主主体名称")
    private String companyName;

    @ColumnDefine(comment = "投放账号ID")
    private Long advertiserId;

    @ColumnDefine(comment = "子账户创建时间")
    private Long createTimeMs;

    @ColumnDefine(comment = "双月消耗标记（JSON）")
    private String biMonthConsumeStatus;


}
