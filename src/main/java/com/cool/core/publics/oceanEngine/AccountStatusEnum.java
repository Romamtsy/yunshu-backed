package com.cool.core.publics.oceanEngine;

/**
 * 广告主账户状态枚举
 */
public enum AccountStatusEnum {
    /**
     * 审核失败/可再次申请
     */
    STATUS_CONFIRM_FAIL("STATUS_CONFIRM_FAIL", "审核失败/可再次申请"),

    /**
     * 审核失败/最终状态
     */
    STATUS_CONFIRM_FAIL_END("STATUS_CONFIRM_FAIL_END", "审核失败/最终状态"),

    /**
     * 修改审核失败
     */
    STATUS_CONFIRM_MODIFY_FAIL("STATUS_CONFIRM_MODIFY_FAIL", "修改审核失败"),

    /**
     * 已禁用
     */
    STATUS_DISABLE("STATUS_DISABLE", "已禁用"),

    /**
     * 已审核
     */
    STATUS_ENABLE("STATUS_ENABLE", "已审核"),

    /**
     * 限制
     */
    STATUS_LIMIT("STATUS_LIMIT", "限制"),

    /**
     * 待审核
     */
    STATUS_PENDING_CONFIRM("STATUS_PENDING_CONFIRM", "待审核"),

    /**
     * 修改审核
     */
    STATUS_PENDING_CONFIRM_MODIFY("STATUS_PENDING_CONFIRM_MODIFY", "修改审核"),

    /**
     * 待验证
     */
    STATUS_PENDING_VERIFIED("STATUS_PENDING_VERIFIED", "待验证"),

    /**
     * 自助开户待验证资质
     */
    STATUS_SELF_SERVICE_UNAUDITED("STATUS_SELF_SERVICE_UNAUDITED", "自助开户待验证资质"),

    /**
     * 等待CRM审核
     */
    STATUS_WAIT_FOR_BPM_AUDIT("STATUS_WAIT_FOR_BPM_AUDIT", "等待CRM审核"),

    /**
     * 待对公验证
     */
    STATUS_WAIT_FOR_PUBLIC_AUTH("STATUS_WAIT_FOR_PUBLIC_AUTH", "待对公验证");

    private final String code;
    private final String description;

    AccountStatusEnum(String code, String description) {
        this.code  = code;
        this.description  = description;
    }

    public String getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    /**
     * 根据code获取枚举
     * @param code 状态码
     * @return 对应的枚举，找不到返回null
     */
    public static AccountStatusEnum getByCode(String code) {
        for (AccountStatusEnum status : values()) {
            if (status.getCode().equals(code))  {
                return status;
            }
        }
        return null;
    }

    /**
     * 判断是否是 已禁用 状态
     * @param code 状态码
     * @return 是否是投放中
     */
    public static boolean isDisable(String code) {
        return STATUS_DISABLE.getCode().equals(code);
    }

    /**
     * 判断是否是有效的状态码
     * @param code 待验证的状态码
     * @return 是否有效
     */
    public static boolean isValid(String code) {
        return getByCode(code) != null;
    }
}