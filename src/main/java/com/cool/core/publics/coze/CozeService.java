package com.cool.core.publics.coze;

import cn.hutool.json.JSONObject;
import com.google.gson.*;
import com.lark.oapi.service.base.BaseService;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import okhttp3.logging.HttpLoggingInterceptor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.rmi.RemoteException;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;


@Component
@Slf4j(topic = "扣子服务")
public class CozeService {

    private static final String API_URL = "https://api.coze.cn/v1/workflow/stream_run";
    private static final String API_TOKEN = "pat_uev6aIEIV3zkpgEuIyqrBtJdDeCQdTv0OrCznerDr3fwQFHoasvbZfxJWVQStnno";


    /**
     * 调用扣子接口
     * @param workflowId 服务id
     * @param parameters 请求参数
     * @throws IOException IO异常
     */
    public List<JsonObject> cozePutService(
            String workflowId,Map<String, Object> parameters
    ) throws IOException, NoSuchAlgorithmException {
        // 1. 构建请求体
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("workflow_id",  workflowId);
        requestBody.put("parameters",  parameters);

        // 2. 创建HTTP客户端
        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(600, TimeUnit.SECONDS)  // 长轮询接口建议10分钟
                .addInterceptor(new HttpLoggingInterceptor().setLevel(HttpLoggingInterceptor.Level.BODY))
                .build();

        // 3. 发送请求
        Request request = new Request.Builder()
                .url(API_URL)
                .post(RequestBody.create(
                        new Gson().toJson(requestBody),
                        MediaType.parse("application/json")
                ))
                .addHeader("Authorization", "Bearer " + API_TOKEN)
                .build();

        try (Response response = client.newCall(request).execute())  {
            // 4. 处理响应
            if (!response.isSuccessful())  {
                System.err.println(" 请求失败: " + response.code()  + " - " + response.message());
                throw new RemoteException(" 请求失败: " + response.code()  + " - " + response.message());
            }

            // 流式响应处理（假设返回NDJSON）
            String responseBody = response.body().string();
            String[] lines = responseBody.split("\n");
            // 解析第一层JSON
            String jsonStr = "";
            for (int i = 0; i < lines.length; i++) {
                if (lines[i].equals("event: Message")){
                    jsonStr = lines[i+1].substring(6).trim();
                }
            }

            JsonObject data = JsonParser.parseString(jsonStr).getAsJsonObject();
            // 双层JSON解析
            String content = data.get("content").getAsString();
            JsonObject innerData = JsonParser.parseString(content).getAsJsonObject();
            // 安全获取数组并转换为List<String>
            List<JsonObject> result = new ArrayList<>();
            if (innerData.has("outList"))  {
                JsonArray jsonArray = innerData.getAsJsonArray("outList");
                for (JsonElement element : jsonArray) {
                    result.add(element.getAsJsonObject());
                }
            }
            return result;

        } catch (IOException e) {
            System.err.println(" 网络异常: " + e.getMessage());
            e.printStackTrace();
            throw new RemoteException(" 网络异常: " + e.getMessage());
        }

    }

}
