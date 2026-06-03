package com.cool.core.publics.feishu;

import com.alibaba.fastjson2.JSONObject;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

public class GetAppAccessToken {

    /**
     * 获取飞书租户访问令牌
     * @return 令牌字符串
     */
    public static String GetTenantAccessToken() {
        try {
        // 请求体JSON
        String requestBody = String.format(
                "{\"app_id\":\"%s\",\"app_secret\":\"%s\"}",
                FeiShuEnum.APP_ID, FeiShuEnum.APP_SECRET
        );
        HttpClient client = HttpClient.newHttpClient();
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(FeiShuEnum.DOMAIN + FeiShuEnum.APP_ACCESS_TOKEN))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                .build();

            HttpResponse<String> response = client.send(
                    request,
                    HttpResponse.BodyHandlers.ofString()
            );
            // 使用Jackson解析响应
            JSONObject tokenResponse = JSONObject.parseObject(response.body());
            String tenantAccessToken = tokenResponse.getString("tenant_access_token");
            return tenantAccessToken;
        }  catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
}
