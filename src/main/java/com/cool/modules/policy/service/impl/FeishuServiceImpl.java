package com.cool.modules.policy.service.impl;

import cn.hutool.http.HttpRequest;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.cool.modules.policy.service.FeishuService;
import org.springframework.stereotype.Service;

@Service
public class FeishuServiceImpl implements FeishuService {

    // 🚨 强烈建议：测试联调通过后，将这些配置移到 application.yml 中！
    private static final String APP_ID = "cli_a8a05643feb4901c";
    private static final String APP_SECRET = "mNz8nMNCHNoxVWp03tWulJS3CqqQdN5l";

    /**
     * 获取飞书 tenant_access_token
     */
    private String getTenantAccessToken() {
        String url = "https://open.feishu.cn/open-apis/auth/v3/tenant_access_token/internal";
        JSONObject payload = new JSONObject();
        payload.set("app_id", APP_ID);
        payload.set("app_secret", APP_SECRET);

        String response = HttpRequest.post(url).body(payload.toString()).execute().body();
        return JSONUtil.parseObj(response).getStr("tenant_access_token");
    }

    @Override
    public String createApprovalInstance(String feishuUserId, String approvalCode, String widgetId, String content) {
        // 构建表单数据，使用动态传入的 widgetId
        JSONObject formItem = new JSONObject();
        formItem.set("id", widgetId);
        formItem.set("type", "textarea"); // 固定为多行文本
        formItem.set("value", content);

        JSONArray formValues = new JSONArray();
        formValues.add(formItem);
        return createApprovalInstance(feishuUserId, approvalCode, formValues);
    }

    @Override
    public String createApprovalInstance(String feishuUserId, String approvalCode, JSONArray formValues) {
        String token = getTenantAccessToken();
        String url = "https://open.feishu.cn/open-apis/approval/v4/instances";

        JSONObject payload = new JSONObject();
        payload.set("approval_code", approvalCode);
        payload.set("user_id", feishuUserId);
        payload.set("form", formValues.toString());

        String result = HttpRequest.post(url)
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .body(payload.toString())
                .execute()
                .body();

        JSONObject resJson = JSONUtil.parseObj(result);
        if (resJson.getInt("code") == 0) {
            return resJson.getJSONObject("data").getStr("instance_code");
        } else {
            throw new RuntimeException("飞书审批发起失败: " + resJson.getStr("msg"));
        }
    }

    @Override
    public String getApprovalInstanceStatus(String instanceCode) {
        System.out.println("   [飞书 API] 开始请求获取 tenant_access_token...");
        String token = getTenantAccessToken();
        // 飞书查询单个审批实例详情的接口
        String url = "https://open.feishu.cn/open-apis/approval/v4/instances/" + instanceCode;

        System.out.println("   [飞书 API] 开始发起 GET 请求查询状态...");
        String response = HttpRequest.get(url)
                .header("Authorization", "Bearer " + token)
                .execute().body();

        System.out.println("   [飞书 API] 收到飞书的原始返回报文: \n   " + response);

        JSONObject resObj = JSONUtil.parseObj(response);
        if (resObj.getInt("code") == 0) {
            // 返回飞书的实际状态：PENDING(审批中), APPROVED(同意), REJECTED(拒绝), CANCELED(撤回)
            return resObj.getJSONObject("data").getStr("status");
        } else {
            System.err.println("   [飞书 API] ❌ 查询飞书单号失败: " + resObj.getStr("msg"));
            return "ERROR";
        }
    }
}
