package com.cool.core.publics.xiaohongshu;

import com.cool.modules.xhs.dto.SubAccountResp;
import okhttp3.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import java.io.IOException;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;



public class XhsApiUtil {

    private static final Logger log = LoggerFactory.getLogger(XhsApiUtil.class);

    // 统一的 HTTP 客户端
    private static final OkHttpClient client = new OkHttpClient();


    /**
     * 通用 POST 请求方法
     *
     * @param url   请求地址
     * @param jsonBody 请求体 JSON
     * @param cookieHeader 从数据库中取出的 cookie（或通过 XhsLoginUtil 获取）
     * @return 响应字符串
     */
    public static String doPost(String url, String jsonBody, String cookieHeader) throws IOException {
        RequestBody body = RequestBody.create(
                jsonBody,
                MediaType.parse("application/json; charset=UTF-8")
        );

        Request request = new Request.Builder()
                .url(url)
                .post(body)
                .addHeader("authority", "partner.xiaohongshu.com")
                .addHeader("content-type", "application/json;charset=UTF-8")
                .addHeader("cookie", cookieHeader)
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                log.error("❌ 请求失败 [{}]: {}", response.code(), response.message());
                throw new IOException("请求失败，HTTP " + response.code());
            }
            String result = response.body().string();
            log.info("✅ 请求成功: {}", url);
            return result;
        }
    }

    /**
     * 获取小红书投放数据（dashboard）
     */
    public static String getDashboardData(String cookieHeader,int pageNo, int pageSize,String startDate, String endDate) throws IOException {
        String url = "https://partner.xiaohongshu.com/api/vision/dashboard/target_detail_list";
        String jsonBody = """
                {
                  "viewAlias": "partner_dataCenter_selfAnalysis_daiLiView",
                  "sorts": [],
                  "page": {"pageNo":%d, "pageSize":%d},
                  "frontFilterList": [
                    {
                      "foldType": 0,
                      "filterField": "time_dim",
                      "filterFieldName": "时间维度",
                      "require": 1,
                      "filterType": 20,
                      "selectFilter": {
                        "valueSource": 0,
                        "selectLabels": [
                          {"labelValue": "all_key", "labelName": "合计", "selected": 0},
                          {"labelValue": "date_key", "labelName": "按天", "selected": 1},
                          {"labelValue": "week_key", "labelName": "按周", "selected": 0},
                          {"labelValue": "month_key", "labelName": "按月", "selected": 0}
                        ],
                        "selectType": 10,
                        "selectShowType": 0
                      },
                      "hide": 0
                    },
                    {
                      "foldType": 0,
                      "filterField": "date_key",
                      "filterFieldName": "",
                      "require": 1,
                      "filterType": 10,
                      "timeFilter": {
                        "disableRange": 0,
                        "limitMax": 366,
                        "defaultDate": 46,
                        "quickDates": [6,11,16,21,36,41,46,51],
                        "values": ["%s","%s"],
                        "pattern": 10,
                        "timeShowType": 11
                      },
                      "hide": 0
                    }
                  ],
                  "dynamicTargets": [
                    "brand_company_name",
                    "virtual_seller_id",
                    "platform",
                    "first_ad_industry_name",
                    "second_ad_industry_name",
                    "virtual_seller_name",
                    "jj_cash_amount",
                    "jj_zbtg_rctg_cash_income_amt",
                    "jj_zbtg_zbyg_cash_income_amt"
                  ],
                  "extra": null
                }
                """.formatted(pageNo, pageSize, startDate, endDate);;

        return doPost(url, jsonBody, cookieHeader);
    }

    /**
     * 获取小红书主体开户时间（dashboard）
     */
    public static String getDashboardOpenDate(
            String cookieHeader,
            int pageNo,
            int pageSize,
            String startDate,
            String endDate
    ) throws IOException {

        String url = "https://partner.xiaohongshu.com/api/vision/dashboard/target_detail_list";

        String jsonBody = """
                {
                     "viewAlias": "partner_dataCenter_selfAnalysis_daiLiView",
                     "sorts": [],
                     "page": {"pageNo":%d, "pageSize":%d},
                     "frontFilterList": [
                         {
                             "foldType": 0,
                             "filterField": "time_dim",
                             "filterFieldName": "时间维度",
                             "require": 1,
                             "filterType": 20,
                             "selectFilter": {
                                 "valueSource": 0,
                                 "selectLabels": [
                                     {
                                         "labelValue": "all_key",
                                         "labelName": "合计",
                                         "selected": 1
                                     },
                                     {
                                         "selected": 0,
                                         "labelValue": "date_key",
                                         "labelName": "按天"
                                     },
                                     {
                                         "labelValue": "week_key",
                                         "labelName": "按周",
                                         "selected": 0
                                     },
                                     {
                                         "labelName": "按月",
                                         "selected": 0,
                                         "labelValue": "month_key"
                                     }
                                 ],
                                 "selectType": 10,
                                 "selectShowType": 0
                             },
                             "hide": 0
                         },
                         {
                             "foldType": 0,
                             "filterField": "date_key",
                             "filterFieldName": "",
                             "require": 1,
                             "filterType": 10,
                             "timeFilter": {
                                 "disableRange": 0,
                                 "limitMax": 366,
                                 "defaultDate": 0,
                                 "quickDates": [6,11,16,21,36,41,46,51],
                                 "values": ["%s","%s"],
                                 "pattern": 10,
                                 "timeShowType": 11,
                                 "useDate": null
                             },
                             "hide": 0
                         }
                     ],
                     "dynamicTargets": [
                         "brand_company_name",
                         "create_time"
                     ],
                     "extra": null
                 }
        """.formatted(pageNo, pageSize, startDate, endDate);

        return doPost(url, jsonBody, cookieHeader);
    }


    /**
     * 小红书开放平台 — 获取子账户列表（OpenAPI）
     *
     * @param accessToken OAuth2 access_token
     * @param userId      主账号 user_id
     * @param page        第几页，从 1 开始
     * @param pageSize    每页条数
     * @return SubAccountResp 映射后的响应
     */
    public static SubAccountResp getSubAccounts(String accessToken, String userId, int page, int pageSize) {

        String url = XhsEnum.API_SUB_ACCOUNT_URL;

        String json = String.format(
                "{\"user_id\":\"%s\",\"page\":%d,\"page_size\":%d}",
                userId, page, pageSize
        );

        RequestBody body = RequestBody.create(json, MediaType.parse("application/json;charset=UTF-8"));

        Request request = new Request.Builder()
                .url(url)
                .post(body)
                .addHeader("Access-Token", accessToken)
                .addHeader("Content-Type", "application/json")
                .build();

        try (Response resp = client.newCall(request).execute()) {

            if (!resp.isSuccessful()) {
                log.error("❌ OpenAPI 请求失败 [{}] {}", resp.code(), resp.message());
                return null;
            }

            String result = resp.body().string();
            log.info("📥 OpenAPI 请求成功: {}", url);

            return com.alibaba.fastjson2.JSON.parseObject(result, SubAccountResp.class);

        } catch (Exception e) {
            log.error("❌ 调用 OpenAPI 接口异常", e);
            return null;
        }
    }




    /**
     * 乘风平台 — 获取操作记录
     *
     * @param accessToken  token_type = xhs-access-token-chengfeng 的 access_token（从数据库获取）
     * @param vSellerId    子账户 ID
     * @param pageNum      页码
     * @param pageSize     每页条数
     * @param start        开始时间 yyyy-MM-dd
     * @param end          结束时间 yyyy-MM-dd
     * @return JSONObject  接口返回 JSON
     */
    public static com.alibaba.fastjson2.JSONObject fetchChengfengPage(
            String accessToken,
            String vSellerId,
            int pageNum,
            int pageSize,
            String start,
            String end
    ) {

        // 乘风 Cookie 格式：access-token-chengfeng.xiaohongshu.com=xxxx;
        String cookieHeader = XhsEnum.CHENGFENG_COOKIE_KEY + accessToken + ";";

        String url = XhsEnum.API_CHENGFENG_RTB_HISTORY;

        String jsonBody = String.format("""
                {
                    "pageNum": %d,
                    "pageSize": %d,
                    "startTime": "%s",
                    "endTime": "%s",
                    "name": "",
                    "level": -1,
                    "ids": [],
                    "optType": -1
                }
                """, pageNum, pageSize, start, end);

        RequestBody body = RequestBody.create(
                jsonBody,
                MediaType.parse("application/json;charset=UTF-8")
        );

        Request request = new Request.Builder()
                .url(url)
                .post(body)
                .addHeader("Cookie", cookieHeader)
                .addHeader("v-seller-id", vSellerId)
                .addHeader("Content-Type", "application/json")
                .build();

        try (Response response = client.newCall(request).execute()) {

            if (!response.isSuccessful()) {
                log.error("❌ 乘风接口请求失败 [{}] {}", response.code(), response.message());
                return null;
            }

            String result = response.body().string();
//            log.info("📥 乘风接口请求成功: {}", url);

            return com.alibaba.fastjson2.JSON.parseObject(result);

        } catch (Exception e) {
            log.error("❌ 调用乘风平台异常", e);
            return null;
        }
    }


    /**
     * 聚光平台 — 获取操作记录单页（原始 JSON）
     *
     * 对应 python 的：
     * https://adapi.xiaohongshu.com/api/open/jg/history/list
     *
     * @param accessToken  token_type = xhs-token 的 access_token（从数据库获取）
     * @param advertiserId 广告主 ID（从 user 表取 advertiser_id）
     * @param page         页码
     * @param pageSize     每页条数（固定 50）
     * @param startDate    yyyy-MM-dd
     * @param endDate      yyyy-MM-dd
     * @return fastjson2 JSONObject
     */
    public static com.alibaba.fastjson2.JSONObject fetchJuguangPage(
            String accessToken,
            String advertiserId,
            int page,
            int pageSize,
            String startDate,
            String endDate
    ) {

        String url = XhsEnum.API_JUGUANG_HISTORY_LIST;

        String jsonBody = String.format("""
            {
              "advertiser_id": "%s",
              "start_time": "%s",
              "end_time": "%s",
              "page": %d,
              "page_size": %d
            }
            """, advertiserId, startDate, endDate, page, pageSize);

        RequestBody body = RequestBody.create(
                jsonBody,
                MediaType.parse("application/json;charset=UTF-8")
        );

        Request request = new Request.Builder()
                .url(url)
                .post(body)
                .addHeader("Access-Token", accessToken)
                .addHeader("Content-Type", "application/json")
                .build();

        try (Response response = client.newCall(request).execute()) {

            if (!response.isSuccessful()) {
                log.error("❌ 聚光接口请求失败 [{}] {}", response.code(), response.message());
                return null;
            }

            String result = response.body().string();
//            log.info("📥 聚光接口请求成功: {}", url);

            return com.alibaba.fastjson2.JSON.parseObject(result);

        } catch (Exception e) {
            log.error("❌ 调用聚光平台异常", e);
            return null;
        }
    }


    /**
     * 获取小红书SPU明细数据（dashboard）
     */
    public static String getSPUDetailData(String cookieHeader,int pageNo, int pageSize,String startDate, String endDate) throws IOException {
        String url = "https://partner.xiaohongshu.com/api/vision/dashboard/target_detail_list";
        String jsonBody = """
                {
                  "reportCode": "",
                  "viewAlias": "partner_dataCenter_spuSeed_spuDetailView",
                  "sorts": [{"sortField": "rtb_cash_cost", "sortType": "desc"}],
                  "page": {"pageNo":%d, "pageSize":%d},
                  "frontFilterList": [
                                {
                                  "hide": 0,
                                  "foldType": 0,
                                  "filterField": "date_key",
                                  "filterFieldName": "统计周期",
                                  "require": 1,
                                  "filterType": 10,
                                  "timeFilter": {
                                    "disableRange": 0,
                                    "limitMax": 366,
                                    "defaultDate": 46,
                                    "quickDates": [16,21,31,46,56],
                                    "values": ["%s","%s"],
                                    "disableDateStrs": ["2024-01-01"],
                                    "pattern": 10,
                                    "timeShowType": 11
                                  }
                                },
                                {
                                  "filterField": "agent_company_name",
                                  "filterFieldName": "代理商名称",
                                  "require": 1,
                                  "filterType": 40,
                                  "textFilter": {
                                    "fields": ["agent_company_name"],
                                    "selectType": 10,
                                    "values": ["杭州年果文化传媒有限公司"],
                                    "operate": 120,
                                    "valueSource": 1,
                                    "disabled": true
                                  },
                                  "hide": 0
                                }
                  ],
                  "dynamicTargets": [
                                "spu_name","spu_id","commercial_taxonomy_name2","commercial_taxonomy_name1","brand_name",
                                "virtual_seller_id","virtual_seller_name","brand_company_name",
                                "agent_mode","is_exclusive","is_always_on_spu",
                                "rtb_cash_cost","seeding_cash_cost","closed_ark_cash_cost","clue_cash_cost",
                                "imp_cnt","click_cnt","ctr",
                                "note_read_num_info","search_num_info","nps_info","aips_crowd_level_info"
                  ],
                  "extra": null
                }
                """.formatted(pageNo, pageSize, startDate, endDate);;

        return doPost(url, jsonBody, cookieHeader);
    }


    /**
     * 获取解绑笔记监控数据（partner_dataCenter_spuSeed_unbindNoteMonitor）
     */
    public static String getUnbindNoteDetailData(
            String cookieHeader,
            int pageNo,
            int pageSize,
            String startDate,
            String endDate
    ) throws IOException {

        String url = "https://partner.xiaohongshu.com/api/vision/dashboard/target_detail_list";

        String jsonBody = """
            {
              "reportCode": "",
              "viewAlias": "partner_dataCenter_spuSeed_unbindNoteMonitor",
              "dynamicTargets": [
                "note_id",
                "note_title",
                "note_url",
                "virtual_seller_id",
                "virtual_seller_name",
                "brand_company_name",
                "cost"
              ],
              "frontFilterList": [
                {
                  "foldType": 0,
                  "filterField": "date_key",
                  "filterFieldName": "统计周期",
                  "require": 1,
                  "filterType": 10,
                  "timeFilter": {
                    "disableRange": 4,
                    "limitMax": 180,
                    "defaultDate": 0,
                    "quickDates": [16,21,31,46,56],
                    "values": ["%s","%s"],
                    "disableDateStrs": ["2024-01-01"],
                    "pattern": 10,
                    "timeShowType": 11
                  },
                  "hide": 0,
                  "foldType": 0
                },
                {
                  "require": 0,
                  "tip": "代理商",
                  "filterType": 40,
                  "textFilter": {
                    "defaultValue": "",
                    "valueSource": 1,
                    "operate": 120,
                    "selectFileds": [],
                    "operateList": [],
                    "caseSensitive": 0,
                    "defaultOperate": 120,
                    "tip": "输入代理商名称",
                    "fields": ["partner_agent_name"],
                    "selectType": 10,
                    "values": ["杭州年果文化传媒有限公司"],
                    "disabled": true
                  },
                  "hide": 0,
                  "foldType": 0,
                  "filterField": "partner_agent_name",
                  "filterFieldName": "代理商"
                }
              ],
              "page": {
                "pageNo": %d,
                "pageSize": %d
              },
              "sorts": [
                {
                  "sortField": "cost",
                  "sortType": "desc"
                }
              ],
              "extra": "{\\"needAdUrl\\":\\"1\\"}"
            }
            """.formatted(startDate, endDate, pageNo, pageSize);

        return doPost(url, jsonBody, cookieHeader);
    }

    /**
     * 获取蒲公英平台 - 笔记列表（内容管理页）
     */
    public static String getPgyNoteList(
            String cookieHeader,
            int pageNum,
            int pageSize,
            String startDate,
            String endDate
    ) throws IOException {

        String url = "https://pgy.xiaohongshu.com/api/solar/content/note/list";

        String jsonBody = """
            {
              "operatorUserIds": [],
              "brandUserIds": [],
              "kolIds": [],
              "cooperateType": [],
              "dateType": "2",
              "bizTitle": "",
              "keyword": "",
              "noteId": "",
              "startTime": "%s",
              "endTime": "%s",
              "pageNum": %d,
              "pageSize": %d,
              "sorts": [],
              "spuIds": [],
              "collectionTypeList": []
            }
            """.formatted(startDate, endDate, pageNum, pageSize);

        RequestBody body = RequestBody.create(
                jsonBody,
                MediaType.parse("application/json;charset=UTF-8")
        );

        Request request = new Request.Builder()
                .url(url)
                .post(body)
                .addHeader("authority", "pgy.xiaohongshu.com")
                .addHeader("content-type", "application/json;charset=UTF-8")
                .addHeader("cookie", cookieHeader)
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                log.error("❌ 请求失败 [{}]: {}", response.code(), response.message());
                throw new IOException("请求失败，HTTP " + response.code());
            }
            String result = response.body().string();
            log.info("📌 [PGY] 获取笔记列表成功，第 {} 页", pageNum);
            return result;
        }
    }





    /**
     * 获取小红书合作平台 - 用户分页
     *
     * 对应 URL:
     * https://partner.xiaohongshu.com/api/partner/user/page
     *
     * @param cookieHeader ads-partner-sid=xxxx 这样的 Cookie
     * @param pageIndex 页码（从 1 开始）
     * @param pageSize 每页条数
     */
    public static com.alibaba.fastjson2.JSONObject getUserPage(
            String cookieHeader,
            int pageIndex,
            int pageSize
    ) {
        // 组合 URL（小红书这个接口是 GET）
        String url = XhsEnum.API_USER_PAGE
                + "?status=ACTIVE"
                + "&pageIndex=" + pageIndex
                + "&pageSize=" + pageSize;

        Request request = new Request.Builder()
                .url(url)
                .get()
                .addHeader("cookie", cookieHeader)
                .addHeader("authority", "partner.xiaohongshu.com")
                .addHeader("content-type", "application/json;charset=UTF-8")
                .build();

        try (Response response = client.newCall(request).execute()) {

            if (!response.isSuccessful()) {
                log.error("❌ 用户分页接口失败 [{}]: {}", response.code(), response.message());
                return null;
            }

            String result = response.body().string();
            log.info("📥 用户分页调用成功 page={}", pageIndex);

            return com.alibaba.fastjson2.JSON.parseObject(result);

        } catch (Exception e) {
            log.error("❌ 用户分页接口异常", e);
            return null;
        }
    }




}
