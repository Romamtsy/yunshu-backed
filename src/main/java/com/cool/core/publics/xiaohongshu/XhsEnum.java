package com.cool.core.publics.xiaohongshu;

public class XhsEnum {

    /** 小红书应用 app_id */
    public static final String XHS_APP_ID = "5027";

    /** 小红书应用 secret */
    public static final String XHS_SECRET = "qWMNkFplPkMHWofw";

    /** 获取 access_token */
    public static final String API_ACCESS_TOKEN_URL =
            "https://adapi.xiaohongshu.com/api/open/oauth2/access_token";

    /** 刷新 access_token */
    public static final String API_REFRESH_TOKEN_URL =
            "https://adapi.xiaohongshu.com/api/open/oauth2/refresh_token";

    /** 获取子账户列表接口 */
    public static final String API_SUB_ACCOUNT_URL =
            "https://adapi.xiaohongshu.com/api/open/jg/account/sub/page";

    /** 代理商主账号 */
    public static final String MAIN_USER_ID = "6612413e0000000007006b28";

    /** 每页条数 */
    public static final Integer PAGE_SIZE = 500;

    /** 请求间隔 ms */
    public static final Long REQUEST_DELAY = 600L;

    // ===================== 乘风平台 =====================
    /** 乘风接口基础域名 */
    public static final String CHENGFENG_HOST =
            "https://chengfeng.xiaohongshu.com";

    /** 乘风 - 操作记录接口 */
    public static final String API_CHENGFENG_RTB_HISTORY =
            CHENGFENG_HOST + "/api/wind/rtb/history/list";

    /** 乘风 Cookie Key（固定） */
    public static final String CHENGFENG_COOKIE_KEY =
            "access-token-chengfeng.xiaohongshu.com=";


    // ===================== 聚光平台 =====================
    /** 聚光 - 操作记录接口（使用 Access-Token） */
    public static final String API_JUGUANG_HISTORY_LIST =
            "https://adapi.xiaohongshu.com/api/open/jg/history/list";


    /** 小红书平台 - 用户管理分页接口 */
    public static final String API_USER_PAGE =
            "https://partner.xiaohongshu.com/api/partner/user/page";






}
