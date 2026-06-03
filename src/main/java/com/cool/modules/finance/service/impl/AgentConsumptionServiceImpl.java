package com.cool.modules.finance.service.impl;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.finance.entity.AgentConsumptionEntity;
import com.cool.modules.finance.mapper.AgentConsumptionMapper;
import com.cool.modules.finance.service.AgentConsumptionService;
import com.cool.modules.general.entity.TokenEntity;
import com.cool.modules.general.service.TokenService;
import com.mybatisflex.core.query.QueryWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class AgentConsumptionServiceImpl
        extends BaseServiceImpl<AgentConsumptionMapper, AgentConsumptionEntity>
        implements AgentConsumptionService {

    @Resource
    private TokenService tokenService;

    private static final OkHttpClient client = new OkHttpClient();

    //-----------------------------
    // 平台域名配置
    //-----------------------------
    private static final Map<String, String> PLATFORM_HOST = Map.of(
            "AD", "api.oceanengine.com",
            "本地推", "api.oceanengine.com",
            "千川", "ad.oceanengine.com"
    );

    private static final String API_PATH = "/open_api/2/agent/adv/cost_report/list/query/";
    private static final int PAGE_SIZE = 100;

    //-----------------------------
    // 主入口：同步（拉取 + 去重 + 入库）
    //-----------------------------
    @Override
    public int syncAgentConsumption(LocalDate start, LocalDate end) {

        log.info("🚀【代理商消耗同步开始】日期区间 {} ～ {}", start, end);

        List<AgentConsumptionEntity> all = fetchAllAgentConsumption(start, end);

        if (all.isEmpty()) {
            log.warn("⚠ 未获取到任何消耗数据");
            return 0;
        }

        // -------- 去重逻辑 --------
        Set<String> exists = list().stream()
                .map(e -> e.getTransferTargetSerial())
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        List<AgentConsumptionEntity> insertList = new ArrayList<>();

        for (AgentConsumptionEntity e : all) {
            String key = e.getTransferTargetSerial();

            if (key != null && !exists.contains(key)) {
                insertList.add(e);
            }
        }


        // -------- 存库 --------
        if (!insertList.isEmpty()) {
            saveBatch(insertList);
        }

        log.info("🎉【代理商消耗同步完成】新增 {} 条记录", insertList.size());
        return insertList.size();
    }

    //-----------------------------
    // 获取所有平台全部 agent 的消耗数据
    //-----------------------------
    public List<AgentConsumptionEntity> fetchAllAgentConsumption(LocalDate start, LocalDate end) {

        List<AgentConsumptionEntity> result = new ArrayList<>();

        // 与 Python 完全对应的平台配置
        List<Object[]> CONFIGS = Arrays.asList(
                new Object[]{List.of(1634292969254915L, 1818135591747658L), "AD"},
                new Object[]{List.of(1696270386395213L), "千川"},
                new Object[]{List.of(1740675262253070L, 1818135551348938L), "本地推"}
        );

        for (Object[] cfg : CONFIGS) {

            List<Long> agentList = (List<Long>) cfg[0];
            String platform = (String) cfg[1];

            log.info("📌 开始处理平台：{}", platform);

            String token = loadPlatformToken(platform);

            for (Long agentId : agentList) {
                result.addAll(fetchOneAgent(platform, agentId, token, start, end));
            }
        }

        log.info("📦 全平台消耗数据获取完成，共 {} 条", result.size());
        return result;
    }

    //-----------------------------
    // 为平台加载对应 token
    //-----------------------------
    private String loadPlatformToken(String platform) {

        String type = platform.equals("千川") ? "qianchuan" : "ad";

        return tokenService.list(
                QueryWrapper.create().eq(TokenEntity::getTokenType, type)
        ).get(0).getAccessToken();
    }

    //-----------------------------
    // 获取一个平台 + 一个 agent 的分页数据
    //-----------------------------
    private List<AgentConsumptionEntity> fetchOneAgent(
            String platform, Long agentId, String token,
            LocalDate startDate, LocalDate endDate) {

        List<AgentConsumptionEntity> list = new ArrayList<>();
        int page = 1;

        while (true) {

            JSONObject body = new JSONObject();
            body.put("agent_id", agentId);
            body.put("start_date", startDate.toString());
            body.put("end_date", endDate.toString());
            body.put("filtering", new JSONObject());   // 不筛选广告类型
            body.put("page", page);
            body.put("page_size", PAGE_SIZE);

            JSONObject resp = post(platform, body, token);

            if (resp == null || resp.getIntValue("code") != 0) {
                log.warn("❌ 平台 {} agent {} 第 {} 页失败: {}", platform, agentId, page, resp);
                break;
            }

            JSONArray arr = resp.getJSONObject("data").getJSONArray("list");
            if (arr == null || arr.isEmpty()) break;

            for (int i = 0; i < arr.size(); i++) {
                list.add(convert(platform, arr.getJSONObject(i)));
            }

            int total = resp.getJSONObject("data")
                    .getJSONObject("page_info")
                    .getIntValue("total_number");

            if (list.size() >= total) break;

            page++;
        }

        log.info("📍 平台 {} agent {} 共获取 {} 条", platform, agentId, list.size());
        return list;
    }

    //-----------------------------
    // 发送 POST 请求
    //-----------------------------
    private JSONObject post(String platform, JSONObject body, String token) {

        String host = PLATFORM_HOST.get(platform);
        String url = "https://" + host + API_PATH;

        log.info("🌐 POST {}", url);

        Request request = new Request.Builder()
                .url(url)
                .addHeader("Access-Token", token)
                .addHeader("Content-Type", "application/json")
                .post(RequestBody.create(body.toJSONString(), MediaType.parse("application/json")))
                .build();

        try (Response response = client.newCall(request).execute()) {

            if (!response.isSuccessful()) {
                log.error("HTTP 调用失败: {}", response.code());
                return null;
            }

            return JSON.parseObject(response.body().string());

        } catch (Exception e) {
            log.error("POST 异常: {}", e.getMessage());
            return null;
        }
    }

    //-----------------------------
    // JSON → Entity 转换
    //-----------------------------
    private AgentConsumptionEntity convert(String platform, JSONObject obj) {

        AgentConsumptionEntity e = new AgentConsumptionEntity();

        double cost = obj.getDouble("no_grant_cost") / 100000;

        e.setDateKey(obj.getString("attribution_date"));
        e.setPlatform(platform);
        e.setTransferTargetSerial(obj.getString("unique_key"));
        e.setAdvertiserId(String.valueOf(obj.getLong("adv_id")));
        e.setCustomerName(obj.getString("customer_name"));
        e.setCost(cost);

        return e;
    }
}
