package com.cool.core.publics.oceanEngine;

/**
 * 素材审核状态枚举
 */
public enum MaterialStatusEnum {
    /**
     * 广告主超出预算
     */
    MATERIAL_STATUS_ADV_OFFLINE_BUDGET("MATERIAL_STATUS_ADV_OFFLINE_BUDGET", "广告主超出预算"),

    /**
     * 广告主接近预算
     */
    MATERIAL_STATUS_ADV_PRE_OFFLINE_BUDGET("MATERIAL_STATUS_ADV_PRE_OFFLINE_BUDGET", "广告主接近预算"),

    /**
     * 新建审核中
     */
    MATERIAL_STATUS_AUDIT("MATERIAL_STATUS_AUDIT", "新建审核中"),

    /**
     * 关联锚点不可投
     */
    MATERIAL_STATUS_AWEME_ANCHOR_DISABLED("MATERIAL_STATUS_AWEME_ANCHOR_DISABLED", "关联锚点不可投"),

    /**
     * 已删除
     */
    MATERIAL_STATUS_DELETE("MATERIAL_STATUS_DELETE", "已删除"),

    /**
     * 已暂停
     */
    MATERIAL_STATUS_DISABLE("MATERIAL_STATUS_DISABLE", "已暂停"),

    /**
     * 已终止
     */
    MATERIAL_STATUS_FROZEN("MATERIAL_STATUS_FROZEN", "已终止"),

    /**
     * 直播间关闭
     */
    MATERIAL_STATUS_LIVE_ROOM_OFF("MATERIAL_STATUS_LIVE_ROOM_OFF", "直播间关闭"),

    /**
     * 素材已删除
     */
    MATERIAL_STATUS_MATERIAL_DELETE("MATERIAL_STATUS_MATERIAL_DELETE", "素材已删除"),

    /**
     * 不在投放时段
     */
    MATERIAL_STATUS_NO_SCHEDULE("MATERIAL_STATUS_NO_SCHEDULE", "不在投放时段"),

    /**
     * 审核不通过
     */
    MATERIAL_STATUS_OFFLINE_AUDIT("MATERIAL_STATUS_OFFLINE_AUDIT", "审核不通过"),

    /**
     * 账户余额不足
     */
    MATERIAL_STATUS_OFFLINE_BALANCE("MATERIAL_STATUS_OFFLINE_BALANCE", "账户余额不足"),

    /**
     * 广告超出预算
     */
    MATERIAL_STATUS_OFFLINE_BUDGET("MATERIAL_STATUS_OFFLINE_BUDGET", "广告超出预算"),

    /**
     * 投放中
     */
    MATERIAL_STATUS_OK("MATERIAL_STATUS_OK", "投放中"),

    /**
     * 广告接近预算
     */
    MATERIAL_STATUS_PREOFFLINE_BUGDET("MATERIAL_STATUS_PREOFFLINE_BUGDET", "广告接近预算"),

    /**
     * 关联商品不可投
     */
    MATERIAL_STATUS_PRODUCT_OFFLINE("MATERIAL_STATUS_PRODUCT_OFFLINE", "关联商品不可投"),

    /**
     * 已被项目暂停
     */
    MATERIAL_STATUS_PROJECT_DISABLE("MATERIAL_STATUS_PROJECT_DISABLE", "已被项目暂停"),

    /**
     * 项目超出预算
     */
    MATERIAL_STATUS_PROJECT_OFFLINE_BUDGET("MATERIAL_STATUS_PROJECT_OFFLINE_BUDGET", "项目超出预算"),

    /**
     * 项目接近预算
     */
    MATERIAL_STATUS_PROJECT_PREOFFLINE_BUDGET("MATERIAL_STATUS_PROJECT_PREOFFLINE_BUDGET", "项目接近预算"),

    /**
     * 已被广告暂停
     */
    MATERIAL_STATUS_PROMOTION_DISABLE("MATERIAL_STATUS_PROMOTION_DISABLE", "已被广告暂停"),

    /**
     * 因为quota限额暂停
     */
    MATERIAL_STATUS_PROMOTION_QUOTA_LIMIT("MATERIAL_STATUS_PROMOTION_QUOTA_LIMIT", "因为quota限额暂停"),

    /**
     * 修改审核中
     */
    MATERIAL_STATUS_REAUDIT("MATERIAL_STATUS_REAUDIT", "修改审核中"),

    /**
     * 已完成
     */
    MATERIAL_STATUS_TIME_DONE("MATERIAL_STATUS_TIME_DONE", "已完成"),

    /**
     * 未到达投放时间
     */
    MATERIAL_STATUS_TIME_NO_REACH("MATERIAL_STATUS_TIME_NO_REACH", "未到达投放时间"),

    /**
     * 星广联投任务未开始
     */
    STAR_TASK_NOT_STARTED("STAR_TASK_NOT_STARTED", "星广联投任务未开始"),

    /**
     * 未投放-任务视频不可投放
     */
    MATERIAL_STATUS_VIDEO_NO_ADS("MATERIAL_STATUS_VIDEO_NO_ADS", "未投放-任务视频不可投放");


    private final String code;
    private final String description;

    MaterialStatusEnum(String code, String description) {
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
    public static MaterialStatusEnum getByCode(String code) {
        for (MaterialStatusEnum status : values()) {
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

    /**
     * 判断是否是投放中状态
     * @param code 状态码
     * @return 是否是投放中
     */
    public static boolean isActive(String code) {
        return MATERIAL_STATUS_OK.getCode().equals(code);
    }

    /**
     * 判断是否是暂停/终止状态
     * @param code 状态码
     * @return 是否是暂停/终止状态
     */
    public static boolean isPaused(String code) {
        MaterialStatusEnum status = getByCode(code);
        return status != null &&
                (status == MATERIAL_STATUS_DISABLE ||
                        status == MATERIAL_STATUS_FROZEN ||
                        status == MATERIAL_STATUS_PROMOTION_DISABLE);
    }
}