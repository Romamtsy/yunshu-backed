package com.cool.core.publics.oceanEngine;

/**
 * 广告主账户状态枚举
 */
public enum ReviewResultEnum {

    APPROVE("APPROVE", "审核通过"),

    REJECT("REJECT", "审核拒绝"),

    AUDITING("AUDITING", "审核中"),

    UNREVIEWED("UNREVIEWED", "未审核");


    private final String code;
    private final String description;

    ReviewResultEnum(String code, String description) {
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
    public static ReviewResultEnum getByCode(String code) {
        for (ReviewResultEnum status : values()) {
            if (status.getCode().equals(code))  {
                return status;
            }
        }
        return null;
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