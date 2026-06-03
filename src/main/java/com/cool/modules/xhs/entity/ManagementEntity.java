package com.cool.modules.xhs.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "xhs_User_Management", comment = "小红书-用户管理表")
public class ManagementEntity extends BaseEntity<ManagementEntity> {

    /** 账号渠道 */
    @ColumnDefine(comment = "账号渠道")
    private String accountChannel;

    /** 客户 */
    @ColumnDefine(comment = "客户")
    private String customer;

    /** 客户群 */
    @ColumnDefine(comment = "客户群")
    private String customerGroup;

    /** 用户名 */
    @ColumnDefine(comment = "用户名")
    private String username;

    /** 用户ID */
    @ColumnDefine(comment = "用户ID")
    private String userId;

    /** 状态 */
    @ColumnDefine(comment = "状态")
    private String status;

    /** 所属业务端口 */
    @ColumnDefine(comment = "所属业务端口")
    private String businessPort;

    /** 账号类型 */
    @ColumnDefine(comment = "账号类型")
    private String accountType;

    /** 员工认证状态*/
    @ColumnDefine(comment = "员工认证状态（0 未认证，1 认证通过）")
    private String authStatus;

    /** 邮箱 */
    @ColumnDefine(comment = "邮箱")
    private String email;

    /** 密码（如需可做脱敏处理） */
    @ColumnDefine(comment = "密码")
    private String password;

    /** 是否分配（0 未分配，1 已分配） */
    @ColumnDefine(comment = "是否分配")
    private Integer assigned;

    /** 备注 */
    @ColumnDefine(comment = "备注")
    private String remark;

    /** 是否自用（0 自用，1 非自用） */
    @ColumnDefine(comment = "是否自用")
    private Integer isOur;


    /**
     * 周数是否达标（JSON）
     *
     * 示例结构：
     * {
     *   "1": 1,
     *   "2": 0,
     *   "3": 1
     * }
     *
     * key = weekNo（基于业务周，从 2025-11-03 开始第 1 周）
     * val = 1=达标 0=未达标
     */
    @ColumnDefine(comment = "周数达标 JSON 数据（key=weekNo,val=1/0）", type = "json")
    private String weekStatusJson;



}
