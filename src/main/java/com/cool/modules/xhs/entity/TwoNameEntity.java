package com.cool.modules.xhs.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "xhs_User_Two", comment = "小红书-二代名称表")
public class TwoNameEntity extends BaseEntity<TwoNameEntity> {

    /** 用户名称 */
    @ColumnDefine(comment = "用户名称")
    private String userName;

    /** 二代名称 */
    @ColumnDefine(comment = "二代名称")
    private String twoName;

    /** 二代全称 */
    @ColumnDefine(comment = "二代全称")
    private String twoFullName;

}