package com.cool.core.publics.oceanEngine;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import lombok.extern.slf4j.Slf4j;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

import java.time.LocalDate;
import java.util.List;

@Slf4j
public class OceanEngineClient {

    private static final MediaType JSON = MediaType.parse("application/json");
    private static final String MARKETING_API_END_POINT = "https://api.oceanengine.com";
    private static final String API_MATERIAL_ATTRIBUTES_LIST = "/open_api/2/file/material_attributes/list/";
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .callTimeout(java.time.Duration.ofSeconds(60))
            .build();

    public static JSONObject queryAgentCostReport(
            String accessToken,
            Long agentId,
            LocalDate startDate,
            LocalDate endDate,
            int page,
            int pageSize
    ) throws Exception {
        OkHttpClient client = new OkHttpClient.Builder()
                .callTimeout(java.time.Duration.ofSeconds(60))
                .build();

        JSONObject body = new JSONObject();
        body.put("agent_id", agentId);
        body.put("start_date", startDate.toString());
        body.put("end_date", endDate.toString());
        body.put("page", page);
        body.put("page_size", pageSize);

        JSONObject filtering = new JSONObject();
        filtering.put("pricing_category", 2);
        body.put("filtering", filtering);

        Request request = new Request.Builder()
                .url(OceanQianChuanEnum.API_END_POINT + OceanQianChuanEnum.API_COST_REPORT)
                .post(RequestBody.create(body.toJSONString(), JSON))
                .addHeader("Content-Type", "application/json")
                .addHeader("Access-Token", accessToken)
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new RuntimeException("OceanEngine 请求失败：" + response.code());
            }
            ResponseBody responseBody = response.body();
            return JSONObject.parseObject(responseBody == null ? "{}" : responseBody.string());
        }
    }

    public static JSONObject queryMaterialAttributes(
            String accessToken,
            String accountId,
            String accountType,
            List<String> labels,
            int page,
            int pageSize
    ) throws Exception {
        JSONObject body = buildMaterialAttributesBody(accountId, accountType, labels, page, pageSize);

        Request request = new Request.Builder()
                .url(MARKETING_API_END_POINT + API_MATERIAL_ATTRIBUTES_LIST)
                .post(RequestBody.create(body.toJSONString(), JSON))
                .addHeader("Content-Type", "application/json")
                .addHeader("Access-Token", accessToken)
                .build();

        try (Response response = CLIENT.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new RuntimeException("OceanEngine material attributes request failed: " + response.code());
            }
            ResponseBody responseBody = response.body();
            return JSONObject.parseObject(responseBody == null ? "{}" : responseBody.string());
        }
    }

    public static JSONObject queryMaterialAttributesByGet(
            String accessToken,
            String accountId,
            String accountType,
            List<String> labels,
            int page,
            int pageSize
    ) throws Exception {
        HttpUrl parsedUrl = HttpUrl.parse(MARKETING_API_END_POINT + API_MATERIAL_ATTRIBUTES_LIST);
        if (parsedUrl == null) {
            throw new IllegalArgumentException("Invalid OceanEngine material attributes endpoint");
        }

        HttpUrl url = parsedUrl.newBuilder()
                .addQueryParameter("account_id", accountId)
                .addQueryParameter("account_type", accountType)
                .addQueryParameter("filtering", buildMaterialAttributesFiltering(labels).toJSONString())
                .addQueryParameter("page", String.valueOf(page))
                .addQueryParameter("page_size", String.valueOf(pageSize))
                .build();

        Request request = new Request.Builder()
                .url(url)
                .get()
                .addHeader("Access-Token", accessToken)
                .build();

        try (Response response = CLIENT.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new RuntimeException("OceanEngine material attributes GET request failed: " + response.code());
            }
            ResponseBody responseBody = response.body();
            return JSONObject.parseObject(responseBody == null ? "{}" : responseBody.string());
        }
    }

    private static JSONObject buildMaterialAttributesBody(
            String accountId,
            String accountType,
            List<String> labels,
            int page,
            int pageSize
    ) {
        JSONObject body = new JSONObject();
        body.put("account_id", accountId);
        body.put("account_type", accountType);
        body.put("labels", labels);
        body.put("filtering", buildMaterialAttributesFiltering(labels));
        body.put("page", page);
        body.put("page_size", pageSize);
        return body;
    }

    private static JSONObject buildMaterialAttributesFiltering(List<String> labels) {
        JSONObject filtering = new JSONObject();
        filtering.put("material_properties", labels == null ? new JSONArray() : new JSONArray(labels));
        return filtering;
    }
}
