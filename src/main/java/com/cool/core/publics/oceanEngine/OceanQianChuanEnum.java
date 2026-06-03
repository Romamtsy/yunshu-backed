package com.cool.core.publics.oceanEngine;

public class OceanQianChuanEnum {

    public static final String QIANCHUAN_APP_ID = "1805451375298697"; // 千川AppId

    public static final String QIANCHUAN_SECRET = "03f4efad6fb12f916c423932456fc79fd7cb0992"; //

    public static final String API_END_POINT = "https://ad.oceanengine.com"; // 千川Secret

    public static final String API_ACCESS_TOKEN = "/open_api/oauth2/access_token/"; // 获取token

    public static final String API_REFRESH_TOKEN = "/open_api/oauth2/refresh_token/"; // 刷新token

    public static final String API_UNI_AD_PATH = "/open_api/v1.0/qianchuan/uni_promotion/list/"; // 千川-全域-推广列表

    public static final String API_UNI_MATERIAL_PATH = "/open_api/v1.0/qianchuan/uni_promotion/ad/material/get/"; // 千川-全域-素材列表

    public static final String API_NOR_AD_PATH = "/open_api/v1.0/qianchuan/ad/get/"; // 千川-标准-计划列表

    public static final String API_NOR_MATERIAL_PATH = "/open_api/v1.0/qianchuan/ad/material/get/"; // 千川-标准-素材列表

    public static final String API_MATERIAL_PATH = "/open_api/v1.0/qianchuan/video/get/"; // 千川-素材库-素材列表

    public static final Long AGENT_MATERIAL_ID = 1696270386395213L; // 代理商-获取素材代理商ID

    public static final Long AGENT_ACCOUNT_SUBMIT_MATERIAL_ID = 1834419261496330L; // 代理商-推送素材广告主ID

    public static final String API_AGENT_MATERIAL_PATH = "/open_api/2/file/video/agent/get/"; // 代理商-素材库-素材列表

    public static final String API_SUBMIT_PATH = "/open_api/v3.0/security/open_material_audit/"; // 提交审核接口

    public static final String API_RESULT_PATH = "/open_api/v3.0/security/audit_results/"; // 查询审核结果接口

    public static final String API_COST_REPORT = "/open_api/2/agent/adv/cost_report/list/query/"; // 竞价消耗报表


    public static final String API_ADVERTISER_GET = "/open_api/oauth2/advertiser/get/"; // 获取已授权账户
    public static final String API_ADVERTISER_SELECT = "/open_api/2/agent/advertiser/select/"; // 获取代理商下账户ID
    public static final String API_ADVERTISER_INFO = "/open_api/2/advertiser/info/"; // 获取账户详情
}