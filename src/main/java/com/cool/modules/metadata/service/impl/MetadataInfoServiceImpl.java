package com.cool.modules.metadata.service.impl;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.publics.feishu.FeiShuEnum;
import com.cool.core.publics.feishu.GetAppAccessToken;
import com.cool.core.publics.oceanEngine.*;
import com.cool.core.request.R;
import com.cool.modules.account.entity.AccountMonitorEntity;
import com.cool.modules.account.mapper.AccountMonitorMapper;
import com.cool.modules.general.entity.TokenEntity;
import com.cool.modules.general.service.TokenService;
import com.cool.modules.metadata.entity.MetadataInfoEntity;
import com.cool.modules.metadata.mapper.MetadataInfoMapper;
import com.cool.modules.metadata.service.MetadataInfoService;
import com.cool.modules.metamodel.entity.MetamodelAttributeEntity;
import com.cool.modules.metamodel.entity.MetamodelInfoEntity;
import com.cool.modules.metamodel.service.MetamodelAttributeService;
import com.cool.modules.metamodel.service.MetamodelInfoService;
import com.cool.modules.riskcontrol.entity.RiskControlInfoEntity;
import com.cool.modules.riskcontrol.service.RiskControlInfoService;
import com.lark.oapi.service.bitable.v1.model.*;
import com.mybatisflex.core.query.QueryWrapper;
import com.mybatisflex.core.row.Db; // 引入Db工具类，用于跨表查询
import lombok.extern.slf4j.Slf4j;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import static com.cool.modules.metadata.entity.table.MetadataInfoEntityTableDef.METADATA_INFO_ENTITY;
import static com.mybatisflex.core.query.QueryMethods.column;

/**
 * 元数据管理-元数据信息
 */
@Slf4j
@Service
public class MetadataInfoServiceImpl extends BaseServiceImpl<MetadataInfoMapper, MetadataInfoEntity> implements MetadataInfoService {

    private final AccountMonitorMapper accountMonitorMapper;
    private MetamodelInfoService metamodelInfoService;
    private MetamodelAttributeService metamodelAttributeService;
    private final RestTemplate restTemplate;
    private MetadataInfoMapper metadataInfoMapper;
    private TokenService tokenService;
    private RiskControlInfoService riskControlInfoService;
    OkHttpClient client = new OkHttpClient().newBuilder().build();
    MediaType mediaType = MediaType.parse("");
    private static final long RATE_LIMIT_SLEEP_MS = 300;


    // 构造函数注入（推荐）
    public MetadataInfoServiceImpl(RestTemplate restTemplate, MetamodelInfoService metamodelInfoService
            , MetamodelAttributeService metamodelAttributeService, MetadataInfoMapper metadataInfoMapper, TokenService tokenService
            , RiskControlInfoService riskControlInfoService, AccountMonitorMapper accountMonitorMapper) {
        this.restTemplate  = restTemplate;
        this.metamodelInfoService  = metamodelInfoService;
        this.metamodelAttributeService  = metamodelAttributeService;
        this.metadataInfoMapper  = metadataInfoMapper;
        this.tokenService  = tokenService;
        this.riskControlInfoService  = riskControlInfoService;
        this.accountMonitorMapper = accountMonitorMapper;
    }

    /**
     * 构建元数据属性JSON
     * @param metadataInfo 元数据实体
     * @return 处理后的元数据实体
     */
    public MetadataInfoEntity buildMetadataAttributes(MetadataInfoEntity metadataInfo,JSONObject jsonObject) {
        // 1. 根据modelId获取元模型
        MetamodelInfoEntity metamodel = metamodelInfoService.getById(metadataInfo.getModelId());
        if (metamodel == null) {
            throw new RuntimeException("元模型不存在，ID: " + metadataInfo.getModelId());
        }

        // 2. 获取该元模型的所有属性
        List<MetamodelAttributeEntity> attributes = metamodelAttributeService
                .listByModelId(metadataInfo.getModelId());

        // 3. 构建属性JSON对象
        JSONObject attributesJson = new JSONObject();

        // 为每个属性创建默认结构
        attributes.forEach(attr  -> {
            String value = "";
            Object rawValue = jsonObject.get(attr.getAttributeCode());
            if (rawValue != null && !rawValue.toString().isBlank())  {
                value = jsonObject.get(attr.getAttributeCode()).toString();
            }
            attributesJson.put(attr.getAttributeCode(),  value);
        });

        // 4. 设置到元数据中
        metadataInfo.setAttributes(attributesJson);

        return metadataInfo;
    }

    /**
     * 更新元数据属性值
     * @param metadataInfo 元数据实体
     * @param attributeCode 属性编码
     * @param value 属性值
     * @return 更新后的元数据实体
     */
    public MetadataInfoEntity updateAttributeValue(MetadataInfoEntity metadataInfo,
                                                   String attributeCode,
                                                   Object value) {
        JSONObject attributes = metadataInfo.getAttributes();
        if (attributes.containsKey(attributeCode))  {
            JSONObject attrJson = attributes.getJSONObject(attributeCode);
            attrJson.put("value",  value);
            metadataInfo.setAttributes(attributes);
        } else {
            throw new RuntimeException("属性编码不存在: " + attributeCode);
        }
        return metadataInfo;
    }

    /**
     * 直接调用巨量引擎 Open API 获取所有账户（AD + 千川）
     */
    private List<JSONObject> fetchAllAccountsFromApi() {
        List<JSONObject> allAccounts = new ArrayList<>();

        // AD token
        List<TokenEntity> adTokens = tokenService.list().stream()
            .filter(t -> "ad".equals(t.getTokenType()))
            .collect(Collectors.toList());
        if (!adTokens.isEmpty()) {
            String adToken = adTokens.get(0).getAccessToken();
            allAccounts.addAll(fetchAccountsByToken(adToken, OceanADEnum.API_END_POINT, "AD"));
        }

        // 千川 token
        List<TokenEntity> qcTokens = tokenService.list().stream()
            .filter(t -> "qianchuan".equals(t.getTokenType()))
            .collect(Collectors.toList());
        if (!qcTokens.isEmpty()) {
            String qcToken = qcTokens.get(0).getAccessToken();
            allAccounts.addAll(fetchAccountsByToken(qcToken, OceanQianChuanEnum.API_END_POINT, "QIANCHUAN"));
        }

        return allAccounts;
    }

    /**
     * 通过单个 token 调用巨量引擎 3步 API 获取账户列表
     */
    private List<JSONObject> fetchAccountsByToken(String accessToken, String apiEndPoint, String defaultRole) {
        List<JSONObject> result = new ArrayList<>();
        try {
            HttpClient httpClient = HttpClient.newHttpClient();

            // Step 1: 获取已授权 advertiser 列表
            String appId = "AD".equals(defaultRole) ? OceanADEnum.AD_APP_ID : OceanQianChuanEnum.QIANCHUAN_APP_ID;
            String step1Url = apiEndPoint + "/open_api/oauth2/advertiser/get/"
                    + "?access_token=" + accessToken + "&app_id=" + appId;

            // ==========================================
            // 新增：打印请求前的参数（隐藏部分Token以防安全问题，但足够排查）
            // ==========================================
            log.info("========== 开始请求巨量引擎 [角色: {}] ==========", defaultRole);
            log.info(">> 请求接口: /open_api/oauth2/advertiser/get/");
            log.info(">> 使用的 APP_ID: {}", appId);
            String displayToken = accessToken != null && accessToken.length() > 10 ? accessToken.substring(0, 10) + "..." : accessToken;
            log.info(">> 使用的 Token: {}", displayToken);

            HttpRequest req1 = HttpRequest.newBuilder().uri(URI.create(step1Url)).GET().build();
            HttpResponse<String> resp1 = httpClient.send(req1, HttpResponse.BodyHandlers.ofString());

            // ==========================================
            // 新增：直接打印巨量引擎返回的原始 JSON
            // ==========================================
            String rawResponseBody = resp1.body();
            log.info("<< 巨量引擎原始返回数据: {}", rawResponseBody);
            log.info("==================================================");

            JSONObject json1 = JSONObject.parseObject(rawResponseBody);

            // ==========================================
            // 第一步容错：增加空指针和错误码的校验
            // ==========================================
            Integer code = json1.getInteger("code");
            if (code != null && code != 0) {
                log.error("❌ 获取 {} 账号列表失败，接口返回错误码: {}，错误信息: {}", defaultRole, code, json1.getString("message"));
                return result; // 直接返回，终止执行，防止空指针
            }

            JSONObject dataObj = json1.getJSONObject("data");
            if (dataObj == null) {
                log.error("❌ 巨量引擎返回的数据结构异常：没有找到 'data' 节点！");
                return result;
            }

            JSONArray advList = dataObj.getJSONArray("list");
            if (advList == null || advList.isEmpty()) {
                log.warn("⚠️ 巨量引擎返回成功，但绑定的账号列表 (list) 为空。");
                return result;
            }

            for (int i = 0; i < advList.size(); i++) {
                JSONObject advObj = advList.getJSONObject(i);
                Long advertiserId = advObj.getLong("advertiser_id");
                String advertiserName = advObj.getString("advertiser_name");

                // Step 2: 获取该 advertiser 下的账户 ID
                List<Long> accountIds = new ArrayList<>();
                int page = 1;
                while (true) {
                    String step2Url = apiEndPoint + "/open_api/2/agent/advertiser/select/"
                            + "?advertiser_id=" + advertiserId + "&page=" + page + "&page_size=100";
                    HttpRequest req2 = HttpRequest.newBuilder().uri(URI.create(step2Url))
                            .header("Access-Token", accessToken).GET().build();
                    HttpResponse<String> resp2 = httpClient.send(req2, HttpResponse.BodyHandlers.ofString());
                    JSONObject json2 = JSONObject.parseObject(resp2.body());

                    // ==========================================
                    // 第二步容错：防止 data 或 list 为空
                    // ==========================================
                    JSONObject dataObj2 = json2.getJSONObject("data");
                    if (dataObj2 == null) {
                        log.warn("⚠️ Step 2 获取账户ID列表失败，未找到 data 节点: {}", json2.toJSONString());
                        break;
                    }

                    JSONArray idArr = dataObj2.getJSONArray("list");
                    if (idArr == null || idArr.isEmpty()) break;
                    for (int j = 0; j < idArr.size(); j++) accountIds.add(idArr.getLong(j));

                    JSONObject pageInfo = dataObj2.getJSONObject("page_info");
                    if (pageInfo == null) break;
                    int totalPage = pageInfo.getIntValue("total_page");
                    if (page >= totalPage) break;
                    page++;
                }

                // Step 3: 批量获取账户详情
                for (int s = 0; s < accountIds.size(); s += 100) {
                    List<Long> batch = accountIds.subList(s, Math.min(s + 100, accountIds.size()));
                    String idsParam = batch.stream().map(String::valueOf).collect(Collectors.joining(","));
                    String step3Url = apiEndPoint + "/open_api/2/advertiser/info/"
                            + "?advertiser_ids=[" + URLEncoder.encode(idsParam, StandardCharsets.UTF_8) + "]";
                    HttpRequest req3 = HttpRequest.newBuilder().uri(URI.create(step3Url))
                            .header("Access-Token", accessToken).GET().build();
                    HttpResponse<String> resp3 = httpClient.send(req3, HttpResponse.BodyHandlers.ofString());
                    JSONObject json3 = JSONObject.parseObject(resp3.body());

                    // ==========================================
                    // 第三步容错：防止 data 或 list 为空
                    // ==========================================
                    // data 直接是数组，不是 {list: [...]}
                    JSONArray dataArr = json3.getJSONArray("data");
                    if (dataArr != null && !dataArr.isEmpty()) {
                        for (int k = 0; k < dataArr.size(); k++) {
                            JSONObject acct = dataArr.getJSONObject(k);
                            JSONObject mapped = new JSONObject();
                            mapped.put("id", acct.getLong("id"));
                            mapped.put("name", acct.getString("name"));
                            mapped.put("company", acct.getString("company"));
                            mapped.put("advertiser_id", advertiserId);
                            mapped.put("advertiser_name", advertiserName);
                            mapped.put("role", acct.containsKey("role") ? acct.getString("role") : defaultRole);
                            mapped.put("status", acct.containsKey("status") ? acct.getString("status") : "STATUS_RUNNING");
                            result.add(mapped);
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.error("fetchAccountsByToken error, role={}, msg={}", defaultRole, e.getMessage(), e);
        }
        return result;
    }

    /**
     * 保存账户元数据及属性值
     * @return
     */
    @Transactional
    public R saveAccount() {
        try {
            List<MetadataInfoEntity> metadataAddList = new ArrayList<>();
            List<MetadataInfoEntity> metadataUpdateList = new ArrayList<>();
            // 1. 直接调用巨量引擎 Open API 获取所有账户
            List<JSONObject> objectList = fetchAllAccountsFromApi();
            if (objectList.isEmpty()) {
                throw new RuntimeException("未获取到任何账户数据");
            }
            log.info("共获取到 {} 个账户，开始同步元数据", objectList.size());

            // 飞书接口获取相关属性值
            int pageSize = 500; // 最大允许的页面大小
            String pageToken = "";  // 初始页码
            List<JSONObject> resList = new ArrayList<>();
            // 构建client

            do {
                // 创建请求对象，设置分页参数
                SearchAppTableRecordReq req = SearchAppTableRecordReq.newBuilder()
                        .appToken("NSjDbGbSSaQ8aIsz5MKcij8lnDe")
                        .tableId("tbl3FGmY4vcAVI06")
                        .pageSize(pageSize)
                        .pageToken(pageToken) // 设置偏移量
                        .searchAppTableRecordReqBody(SearchAppTableRecordReqBody.newBuilder()
                                .build())
                        .build();

                // 发起请求
                SearchAppTableRecordResp resp = FeiShuEnum.CLIENT.bitable().v1().appTableRecord().search(req);

                if (!resp.success())  {
                    throw new RuntimeException("飞书服务异常: " + resp.getMsg());
                }

                SearchAppTableRecordRespBody body = resp.getData();
                List<AppTableRecord> records = Arrays.asList(body.getItems());
                pageToken = body.getPageToken();

                // 处理当前页数据
                List<JSONObject> pageRecords = records.stream()
                        .map(record -> {
                            JSONObject json = new JSONObject();
                            // 过滤空值字段
                            record.getFields().entrySet().stream()
                                    .filter(entry -> entry.getValue()  != null)
                                    .forEach(entry -> json.put(entry.getKey(),  entry.getValue()));
                            return json;
                        })
                        .collect(Collectors.toList());
                pageRecords = pageRecords
                        .stream()
                        .filter(res-> res.getList("公司名称", JSONObject.class) != null)
                        .collect(Collectors.toList());
                resList.addAll(pageRecords);

                // 检查是否还有更多数据
                if (records.size()  < pageSize) {
                    break; // 最后一页，退出循环
                }

            } while (true);

            // 获取客户巡查表
            List<JSONObject> vpList = getVpList();

            // 获取模型/父模型id
            List<MetamodelInfoEntity> metamodelInfoEntityList = metamodelInfoService.list();
            Long modelId = metamodelInfoEntityList.stream().filter(model-> model.getModelCode().equals("account")).collect(Collectors.toList()).get(0).getId();
            Long parentModelId = metamodelInfoEntityList.stream().filter(model-> model.getModelCode().equals("advertiser")).collect(Collectors.toList()).get(0).getId();
            // 获取父元数据
            List<MetadataInfoEntity> metaListOfAdvertiser = list(
                    QueryWrapper.create()
                            .where(MetadataInfoEntity::getModelId)
                            .eq(parentModelId)
            );

            // 获取全部账户元数据
            List<MetadataInfoEntity> metaListOfAccount = list(
                    QueryWrapper.create()
                            .where(MetadataInfoEntity::getModelId)
                            .eq(modelId)
            );
            Set<Long> metaIds = metaListOfAccount.stream()
                    .map(MetadataInfoEntity::getId)
                    .collect(Collectors.toSet());

            // 组合数据源保存至元数据表中
            for (JSONObject obj : objectList){
                String company = obj.getString("company");
                Long id = obj.getLong("id");
                MetadataInfoEntity metadataInfo = new MetadataInfoEntity();
                metadataInfo.setId(id); // ID
                metadataInfo.setModelId(modelId); // 模型ID
                metadataInfo.setParentModelId(parentModelId); // 父模型ID
                metadataInfo.setGetTime(Date.from(Instant.now())); // 获取时间
                metadataInfo.setDataType( obj.getString("role")); // 数据类型
                // 属性值
                JSONObject jsonObject = new JSONObject();
                jsonObject.put("account_name", obj.getString("name")); // 账户名称
                jsonObject.put("agent_id", obj.getString("advertiser_id")); // 代理商id
                jsonObject.put("advertiser_name", company); // 广告主名称
                jsonObject.put("account_status", obj.getString("status")); // 广告主名称
                // 通过广告主名称关联父元数据
                for (MetadataInfoEntity parentMeta: metaListOfAdvertiser) {
                    String advertiserName = parentMeta.getAttributes().get("advertiser_name").toString();
                    if (advertiserName.equals(company)) {
                        metadataInfo.setParentId(parentMeta.getId());
                    }
                }

                jsonObject.put("account_type", obj.getString("role")); // 账户类型

                List<JSONObject> accountList = resList
                        .stream()
                        .filter(res-> res.getList("公司名称", JSONObject.class).get(0).getString("text").equals(company))
                        .collect(Collectors.toList());

                // 商务属性值
                if (accountList.size() > 0){
                    JSONObject account = accountList.get(0);
                    jsonObject.put("businessman", account.getString("商务"));
                    jsonObject.put("recharge_method", account.getString("充值方式"));
                }
                // 巡查属性值
                List<JSONObject> vpReqList = vpList
                        .stream()
                        .filter(res->res.getLong("账户ID").equals(id) )
                        .collect(Collectors.toList());
                if (vpReqList.size() > 0){
                    JSONObject vp = vpReqList.get(0);
                    if (vp.getString("接入情况") != null && vp.getString("接入情况").equals("已接")){
                        jsonObject.put("access_situation","已接");
                    }else {
                        jsonObject.put("access_situation","未接");
                    }
                    if (vp.getString("是否需要监测") != null && vp.getString("是否需要监测").equals("需要")){
                        jsonObject.put("is_need_monitoring","需要");
                    }else {
                        jsonObject.put("is_need_monitoring","不需要");
                    }
                }else {
                    jsonObject.put("is_need_monitoring","不需要");
                    jsonObject.put("access_situation","未接");
                }
                metadataInfo = buildMetadataAttributes(metadataInfo, jsonObject);
                if (metaIds.contains(metadataInfo.getId()))  {
                    metadataUpdateList.add(metadataInfo);
                }else {
                    metadataAddList.add(metadataInfo);
                }
            }
            // 反向查询父级名称是否改变
            Set<Long> advIds = metaListOfAdvertiser.stream()
                    .map(MetadataInfoEntity::getId)
                    .collect(Collectors.toSet());

            metadataUpdateList.forEach(update->{
                if (update.getParentId() != null){
                    if (advIds.contains(update.getParentId())){
                        MetadataInfoEntity advMeta = metaListOfAdvertiser.stream().filter(meta->meta.getId().equals(update.getParentId())).findFirst().get();
                        JSONObject jsonObject = advMeta.getAttributes();
                        String advAdvName = jsonObject.getString("advertiser_name");
                        String accAdvName = update.getAttributes().getString("advertiser_name");
                        if (!advAdvName.equals(accAdvName)){
                            jsonObject.put("advertiser_name", update.getAttributes().get("advertiser_name").toString());
                            advMeta.setAttributes(jsonObject);
                            save(advMeta);
                        }
                    }
                }
            });

            if (metadataAddList.size() > 0){
                saveBatch(metadataAddList,500);
            }
            if (metadataUpdateList.size() > 0){
                updateBatch(metadataUpdateList,500);
            }
            return R.ok();  // 明确返回R对象
        } catch (Exception e) {
            return R.error(500,  "操作失败: " + e.getMessage());
        }
    }

    /**
     * VP-获取巡查表
     * @throws IOException IO异常
     */
    public List<JSONObject> getVpList() throws Exception {
        // 1.3.vp巡查表(接入情况/负责人)
        List<JSONObject> result = new ArrayList<>();
        HttpClient client = HttpClient.newHttpClient();
        String tenantAccessToken = GetAppAccessToken.GetTenantAccessToken();

        HttpRequest requestVp = HttpRequest.newBuilder()
                .uri(URI.create("https://open.feishu.cn/open-apis/sheets/v2/spreadsheets/INYWszYoKhAUDqttpoicbPqEnGe/values/HuC2gl!G:J"))
                .header("Content-Type", "application/json")
                .header("Authorization","Bearer " + tenantAccessToken)
                .build();
        HttpResponse<String> responseVp = client.send(
                requestVp,
                HttpResponse.BodyHandlers.ofString()
        );
        JSONObject vp = JSONObject.parseObject(responseVp.body());
        JSONObject data = JSONObject.parseObject(vp.getString("data"));
        JSONObject valueRange = JSONObject.parseObject(data.getString("valueRange"));
        JSONArray values = valueRange.getJSONArray("values");
        List<String> headers = values.getJSONArray(0)
                .toJavaList(String.class);  // ["负责人", "账户ID"]

        for (int i = 1; i < values.size();  i++) {
            JSONArray row = values.getJSONArray(i);
            JSONObject obj = new JSONObject();
            for (int j = 0; j < headers.size();  j++) {
                String key = headers.get(j);
                Object value = row.get(j);
                // 关键修改：对账户ID去空格
                if ("账户ID".equals(key) && value != null) {
                    value = value.toString().trim();  // 去除首尾空格
                }
                obj.put(key,  value);
            }
            if (obj.get("账户ID") != null && obj.get("账户ID") != "") {
                result.add(obj);
            }
        }

        return result;
    }


    /**
     * 保存 广告主 元数据及属性
     * @return
     */
    @Transactional
    public R saveAdvertiser() {
        // 报表数据维护至系统
        List<MetadataInfoEntity> metadataInfoEntityList = new ArrayList<>();
        List<JSONObject> list = metadataInfoMapper.selectAllForBase();

        // 获取模型id
        List<MetamodelInfoEntity> metamodelInfoEntityList = metamodelInfoService.list();
        Long modelId = metamodelInfoEntityList.stream().filter(model-> model.getModelCode().equals("advertiser")).collect(Collectors.toList()).get(0).getId();

        List<MetadataInfoEntity> oldList = list(
                new QueryWrapper().create().eq(MetadataInfoEntity::getModelId,modelId)
        );
        List<String> advNameList = oldList.stream()
                .map(MetadataInfoEntity::getAttributes) // 获取 JSONObject
                .map(jsonObject -> jsonObject.getString("advertiser_name"))  // 从 JSONObject 获取字段
                .collect(Collectors.toList());

        // 使用根据公司名称去重
        List<JSONObject> distinctList = list.stream()
                .filter(obj -> obj.containsKey("公司名称")) // 确保包含公司名称字段
                .collect(Collectors.collectingAndThen(
                        Collectors.toMap(
                                obj -> obj.get("公司名称"), // 以公司名称作为key
                                Function.identity(),             // 值保持原JSONObject
                                (existing, replacement) -> existing // 如果key重复，保留已存在的
                        ),
                        map -> new ArrayList<>(map.values())  // 转换回List
                ));


        List<String> quWeiAdvertiserNames = com.mybatisflex.core.row.Db.selectListByQuery(
                QueryWrapper.create().select("DISTINCT advertiser_name")
                        .from("qw_wei_policy")
                        .where("advertiser_name IS NOT NULL")
        ).stream().map(row -> row.getString("advertiser_name")).collect(Collectors.toList());

        // 为新增对象赋值
        for (JSONObject jsonObject : distinctList) {
            JSONObject js = new JSONObject();
            MetadataInfoEntity metadataInfo = new MetadataInfoEntity();
            metadataInfo.setModelId(modelId); // 模型ID
            metadataInfo.setGetTime(Date.from(Instant.now())); // 获取时间

            if (jsonObject.containsKey("公司名称"))  {
                String advName = jsonObject.get("公司名称").toString();
                js.put("advertiser_name", advName);

                // ==========================================
                // 🌟 新增：匹配并写入“所属公司”
                // ==========================================
                if (quWeiAdvertiserNames.contains(advName)) {
                    js.put("company_belong", "趣为");
                } else {
                    js.put("company_belong", "好玩");
                }
            }

            if (jsonObject.containsKey("开户时间")){
                js.put("open_date",jsonObject.get("开户时间").toString());
            }
            if (jsonObject.containsKey("商务"))  {
                js.put("businessman",jsonObject.get("商务").toString());
            }
            if (jsonObject.containsKey("标签"))  {
                js.put("tag",jsonObject.get("标签").toString());
            }

            // -------------------------
            // 方案 A：采用旧值（不更新）
            String advertiserName = jsonObject.getString("公司名称");
            MetadataInfoEntity oldRecord = oldList.stream()
                    .filter(o -> {
                        JSONObject attrs = o.getAttributes();
                        if (attrs == null) return false;
                        String oldName = attrs.getString("advertiser_name");
                        return advertiserName.equals(oldName);
                    })
                    .findFirst()
                    .orElse(null);

            if (oldRecord != null) {
                // 取出旧值
                JSONObject oldAttr = oldRecord.getAttributes();
                String oldValue = oldAttr.getString("is_qianchuan");

                log.warn("广告主同步：{}，采用旧值 is_qianchuan={}", advertiserName, oldValue);
                js.put("is_qianchuan", oldValue);
            } else {
                // 没有旧记录（第一次出现）
                log.warn("广告主同步：{}，数据库无旧记录 is_qianchuan=null", advertiserName);
                js.put("is_qianchuan", null);
            }

            // 更新是否千川  使用得时候取消注释 更改下面得token
//            String advertiserName = jsonObject.getString("公司名称");
            String isQianchuan = checkIsQianchuan(advertiserName);
            log.warn("广告主同步：{}, 千川判断结果 is_qianchuan={}", advertiserName, isQianchuan);
            js.put("is_qianchuan", isQianchuan);

            if (jsonObject.containsKey("客户简称"))  {
                js.put("abbreviation", jsonObject.get("客户简称").toString());
            }
            if (jsonObject.containsKey("AM"))  {
                js.put("am",jsonObject.get("AM").toString());
            }
            if (jsonObject.containsKey("客户等级"))  {
                js.put("advertiser_level",jsonObject.get("客户等级").toString());
            }
            if (jsonObject.containsKey("合作状态"))  {
                js.put("cooperation_status",jsonObject.get("合作状态").toString());
            }
            if (jsonObject.containsKey("充值方式"))  {
                js.put("pay_methods",jsonObject.get("充值方式").toString());
            }
            if (jsonObject.containsKey("二代-名称"))  {
                js.put("second_name",jsonObject.get("二代-名称").toString());
            }

            metadataInfo = buildMetadataAttributes(metadataInfo, js);

            if(!advNameList.contains(js.getString("advertiser_name"))){
                metadataInfoEntityList.add(metadataInfo);
            }
        }

        if(metadataInfoEntityList.size() > 0) {
            saveBatch(metadataInfoEntityList);
        }
        return R.ok();  // 明确返回R对象
    }

    public void savePlanAndMaterialDateBase(List<MetadataInfoEntity> metaPlanList,List<MetadataInfoEntity> metaMaterialList,
                                            List<MetadataInfoEntity> newPlanList,List<MetadataInfoEntity> newMaterialList) throws IOException, InterruptedException {
        List<MetadataInfoEntity> addList = new ArrayList<>(); //  新增列表
        List<MetadataInfoEntity> updateList = new ArrayList<>(); //  保存列表
        log.info("---数据分批处理开始---");
        // 6. 分批列表
        // 计划分批 新增/更新列表
        Set<Long> newPlanIdSet = newPlanList.stream()
                .map(MetadataInfoEntity::getId)
                .collect(Collectors.toSet());

        updateList.addAll(metaPlanList.stream()
                .filter(oldPlan -> newPlanIdSet.contains(oldPlan.getId()))
                .map(oldPlan -> {
                    // 找到对应的新计划对象
                    return newPlanList.stream()
                            .filter(newPlan -> newPlan.getId().equals(oldPlan.getId()))
                            .findFirst()
                            .orElse(null);
                })
                .filter(Objects::nonNull)
                .collect(Collectors.toList()));

        addList.addAll(newPlanList.stream()
                .filter(newPlan -> metaPlanList.stream()
                        .noneMatch(oldPlan -> oldPlan.getId().equals(newPlan.getId())))
                .collect(Collectors.toList()));
        // 素材分批 新增/更新列表
        // 先将newMaterialList转换为Map，提高查找效率
        Map<String, MetadataInfoEntity> newMaterialMap = newMaterialList.stream()
                .collect(Collectors.toMap(
                        MetadataInfoEntity::getOnlySign,
                        Function.identity(),
                        (existing, replacement) -> existing // 如果有重复key，保留已有的
                ));

        // 更新列表处理
        updateList.addAll(
                metaMaterialList.stream()
                        .filter(oldMaterial -> newMaterialMap.containsKey(oldMaterial.getOnlySign()))
                        .map(oldMaterial -> {
                            MetadataInfoEntity newMaterial = newMaterialMap.get(oldMaterial.getOnlySign());
                            newMaterial.setId(oldMaterial.getId());  // 关键赋值操作
                            return newMaterial;
                        })
                        .collect(Collectors.toList())
        );

        // 新增列表处理
        List<MetadataInfoEntity> addMaterialList = newMaterialList.stream()
                .filter(newMaterial -> metaMaterialList.stream()
                        .noneMatch(oldMaterial -> oldMaterial.getOnlySign().equals(newMaterial.getOnlySign()))
                )
                .collect(Collectors.toList());

        addList.addAll(
                addMaterialList
        );

//        addList.addAll(newMaterialList);
        log.info("---数据分批处理结束---");

        if (addList.size() > 0){
            saveBatch(addList,1000);
        }
        if (updateList.size() > 0){
            updateBatch(updateList,1000);
        }

        log.info("---添加风控记录开始---");
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        List<RiskControlInfoEntity> riskList = new ArrayList<>();
        for (MetadataInfoEntity meta : addMaterialList) {
            RiskControlInfoEntity risk = new RiskControlInfoEntity();
            JSONObject metaAttr = meta.getAttributes();
            risk.setMaterialId(metaAttr.getLong("material_id"));
            risk.setPlanId(metaAttr.getLong("plan_id"));
            risk.setVideoId(metaAttr.getString("video_id"));
            risk.setAccountId(metaAttr.getLong("account_id"));
            risk.setAccountType(meta.getDataType());
            risk.setAttributes(meta.getAttributes()); // 属性值复制
            String dateStr = meta.getAttributes().getString("create_time");
            if (dateStr != null && !dateStr.isEmpty()) {
                try {
                    Date date = sdf.parse(dateStr);
                    risk.setMaterialCreateTime(date);
                } catch (ParseException e) {
                    throw new RuntimeException(e);
                }
            }
            risk.setForeignKey(meta.getId());
            risk.setHistoricalData(1);
            riskList.add(risk);
        }
        if (riskList.size() > 0){
            riskControlInfoService.saveBatch(riskList,1000);
        }
        log.info("---添加风控记录结束---");
    }

    SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
    SimpleDateFormat dateSdf = new SimpleDateFormat("yyyy-MM-dd");

    /**
     * 获取 AD计划/广告 + 素材 元数据及属性值
     * @return
     */
    @Async
    @Transactional
    public void savePlanAndMaterialAd() throws IOException, InterruptedException {

        // 1.获取 计划/素材 元模型
        List<MetamodelInfoEntity> modelList = metamodelInfoService.list();
        Long planModelId = modelList.stream().filter(model -> model.getModelCode().equals("plan")).toList().get(0).getId();
        Long materialModelId = modelList.stream().filter(model -> model.getModelCode().equals("material")).toList().get(0).getId();
        Long accountModelId = modelList.stream().filter(model -> model.getModelCode().equals("account")).toList().get(0).getId();
        // 2.获取 AD计划/素材/账户 元数据
        QueryWrapper qw = new QueryWrapper();
        qw.select(METADATA_INFO_ENTITY.ALL_COLUMNS).from(METADATA_INFO_ENTITY).as("meta").where(METADATA_INFO_ENTITY.DATA_TYPE.eq("AD"));
        QueryWrapper accountQw = qw.clone().and(METADATA_INFO_ENTITY.MODEL_ID.eq(accountModelId)).and(column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.account_status'))").eq(AccountStatusEnum.STATUS_ENABLE.getCode()));
        QueryWrapper planQw = qw.clone().and(METADATA_INFO_ENTITY.MODEL_ID.eq(planModelId));
        QueryWrapper materialQw = qw.clone().and(METADATA_INFO_ENTITY.MODEL_ID.eq(materialModelId));
        List<MetadataInfoEntity> metaAccountList = mapper.selectListByQuery(accountQw).stream().filter(meta->!meta.getAttributes().getString("agent_id").isEmpty()).toList();
        List<MetadataInfoEntity> metaPlanList = mapper.selectListByQuery(planQw);
        List<MetadataInfoEntity> metaMaterialList = mapper.selectListByQuery(materialQw);
        // 3.token
        List<TokenEntity> tokenList = tokenService.list();
        String adToken = tokenList.stream().filter(token-> token.getTokenType().equals("ad")).toList().get(0).getAccessToken();
        // 4.API
        String API_END_POINT = OceanADEnum.API_END_POINT;
        String API_AD_AD_PATH = OceanADEnum.API_AD_AD_PATH;
        String API_AD_MATERIAL_PATH = OceanADEnum.API_AD_MATERIAL_PATH;

        List<MetadataInfoEntity> newPlanList = new ArrayList<>();
        List<MetadataInfoEntity> newMaterialList = new ArrayList<>();

        // 获取当前日期和30天前的日期
        Date now = new Date();
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(now);
        calendar.add(Calendar.DATE,  -7); // 30
        Date sevenDaysAgo = calendar.getTime();

        // 构建filtering参数（7天前至当天）

        String filtering = String.format(
                "{\"promotion_modify_time_start\":\"%s\",\"promotion_modify_time_end\":\"%s\"}",
                sdf.format(sevenDaysAgo),   // 开始时间：7天前
                sdf.format(now)             // 结束时间：当前时间
        );

        String videoFiltering = String.format(
                "{\"start_time\":\"%s\",\"end_time\":\"%s\"}",
                dateSdf.format(sevenDaysAgo),   // 开始时间：30天前
                dateSdf.format(now)             // 结束时间：当前时间
        );


        // 5.遍历账号数据
        for (int i = 0; i < metaAccountList.size(); i++) {
            MetadataInfoEntity metadataInfoEntity = metaAccountList.get(i);
            Long accountId = metadataInfoEntity.getId();
            JSONObject accountAttr = metadataInfoEntity.getAttributes();
            // 5.1 调用 AD-计划-计划/素材列表 存储 计划/素材
            int page = 1;
            int pageSize = 20;
            do {
                // 分页调用广告接口
                String BODY = String.format("?filtering=%s&advertiser_id=%d&page=%d&page_size=%d",java.net.URLEncoder.encode(filtering,  "UTF-8"), accountId, page,pageSize);
                Request request = new Request.Builder()
                        .url(API_END_POINT + API_AD_AD_PATH + BODY)
                        .method("GET", null)
                        .addHeader("Access-Token", adToken)
                        .build();
                Response response = client.newCall(request).execute();
                JSONObject result = JSONObject.parseObject(response.body().string());
                if (result.getInteger("code").equals(0)){
                    // 拆解data对象
                    JSONObject data = result.getJSONObject("data");
                    List<JSONObject> jsonObjectList = data.getList("list",JSONObject.class);
                    for (JSONObject jsonObject : jsonObjectList) {
                        MetadataInfoEntity planMetadata = new MetadataInfoEntity();
                        planMetadata.setId(jsonObject.getLong("promotion_id")); // 计划id
                        planMetadata.setParentId(jsonObject.getLong("advertiser_id")); // 账户id
                        planMetadata.setModelId(planModelId); // 模型id
                        planMetadata.setParentModelId(accountModelId); // 父模型id
                        planMetadata.setDataType(metadataInfoEntity.getDataType()); // 数据类型

                        JSONObject planAttr = new JSONObject();
                        planAttr.put("promotion_name",jsonObject.getString("promotion_name"));
                        planAttr.put("promotion_create_time",jsonObject.getString("promotion_create_time"));
                        planAttr.put("promotion_modify_time",jsonObject.getString("promotion_modify_time"));
                        planAttr.put("account_id",accountId);
                        planMetadata = buildMetadataAttributes(planMetadata, planAttr);
                        newPlanList.add(planMetadata);

                        JSONObject promotionMaterials = jsonObject.getJSONObject("promotion_materials");
                        if (promotionMaterials != null){
                            List<JSONObject> materialList = promotionMaterials.getList("video_material_list",JSONObject.class);
                            if (materialList == null){
                                log.warn("账户:" + accountId +"," + "分页:" + page + "," + "计划" + planMetadata.getId() + "素材列表为空");
                                continue;
                            }
                            if (materialList.size() > 0){
                                for (JSONObject material : materialList) {
                                    MetadataInfoEntity materialMetadata = new MetadataInfoEntity();
                                    materialMetadata.setParentId(planMetadata.getId()); // 计划id
                                    materialMetadata.setModelId(materialModelId);
                                    materialMetadata.setParentModelId(planMetadata.getModelId());
                                    materialMetadata.setDataType(metadataInfoEntity.getDataType());
                                    materialMetadata.setOnlySign(accountId+"_"+jsonObject.getLong("promotion_id")+"_"+material.getString("material_id"));

                                    JSONObject materialAttr = new JSONObject();
                                    materialAttr.put("material_id",material.getLong("material_id"));
                                    materialAttr.put("video_id",material.getString("video_id"));
                                    materialAttr.put("material_opt_status",material.getString("material_opt_status"));
                                    materialAttr.put("material_type", MaterialTypeEnum.STAND.getCode()); // 标准
                                    materialAttr.put("plan_create_time",jsonObject.getString("promotion_create_time")); // 计划创建时间
                                    materialAttr.put("plan_name",jsonObject.getString("promotion_name")); // 计划名称
                                    materialAttr.put("plan_id",jsonObject.getLong("promotion_id")); // 计划id
                                    materialAttr.put("account_id",accountId); // 账户id
                                    materialAttr.put("account_name",accountAttr.getString("account_name")); // 账户名称
                                    materialAttr.put("advertiser_name",accountAttr.getString("advertiser_name")); // 广告主名称
                                    materialMetadata = buildMetadataAttributes(materialMetadata, materialAttr);
                                    newMaterialList.add(materialMetadata);
                                }
                            }
                        }
                    }
                    if(jsonObjectList.size() < pageSize){
                        break;
                    }
                }else {
                    log.error("账户:" + accountId +"," + "分页:" + page + "," + "AD获取广告列表接口 调用异常" + result);
                    if (result.getInteger("code").equals(40130) || result.getInteger("code").equals(40100)){
                        Thread.sleep(RATE_LIMIT_SLEEP_MS);
                    }
                    if (result.getInteger("code").equals(40002) ){
                        break;
                    }
                    continue;
                }
                page++;
            }while (true);

            // 5.2 调用 AD-素材库-素材列表 存储素材
            int libraryPage = 1;
            int libraryPageSize = 100;
            do {
                // 分页调用广告接口
                String BODY = String.format("?filtering=%s&advertiser_id=%d&page=%d&page_size=%d",java.net.URLEncoder.encode(videoFiltering,  "UTF-8"), accountId, libraryPage , libraryPageSize );
                Request request = new Request.Builder()
                        .url(API_END_POINT + API_AD_MATERIAL_PATH + BODY)
                        .method("GET", null)
                        .addHeader("Access-Token", adToken)
                        .build();
                Response response = client.newCall(request).execute();
                JSONObject result = JSONObject.parseObject(response.body().string());
                if (result.getInteger("code").equals(0)){
                    // 拆解data对象
                    JSONObject data = result.getJSONObject("data");
                    List<JSONObject> jsonObjectList = data.getList("list",JSONObject.class);
                    for (JSONObject jsonObject : jsonObjectList) {
                        MetadataInfoEntity materialMetadata = new MetadataInfoEntity();
                        if (jsonObject == null){
                            log.warn("账户:" + accountId +"," + "分页:" + page + "," + "素材列表为空");
                            continue;
                        }
                        materialMetadata.setParentId(accountId); // 计划id
                        materialMetadata.setModelId(materialModelId);
                        materialMetadata.setParentModelId(accountModelId);
                        materialMetadata.setDataType(metadataInfoEntity.getDataType());
                        materialMetadata.setOnlySign(accountId+"_"+jsonObject.getLong("material_id"));

                        JSONObject materialAttr = new JSONObject();
                        materialAttr.put("material_id",jsonObject.getLong("material_id"));
                        materialAttr.put("video_id",jsonObject.getString("id"));
                        materialAttr.put("material_name",jsonObject.getString("filename"));
                        materialAttr.put("create_time",jsonObject.getString("create_time"));
                        materialAttr.put("material_type", MaterialTypeEnum.MATERIAL_LIBRARY.getCode()); // 素材库
                        materialAttr.put("account_id",accountId); // 账户id
                        materialAttr.put("account_name",accountAttr.getString("account_name")); // 账户名称
                        materialAttr.put("advertiser_name",accountAttr.getString("advertiser_name")); // 广告主名称
                        materialMetadata = buildMetadataAttributes(materialMetadata, materialAttr);
                        newMaterialList.add(materialMetadata);
                    }
                    if(jsonObjectList.size() < pageSize){
                        break;
                    }
                }else {
                    log.warn("账户:" + accountId +"," + "分页:" + page + "," + "AD获取视频素材 接口调用失败"+result);
                    if (result.getInteger("code").equals(40130) || result.getInteger("code").equals(40100)){
                        Thread.sleep(RATE_LIMIT_SLEEP_MS);
                    }
                    if (result.getInteger("code").equals(40002) ){
                        break;
                    }
                    continue;
                }
                libraryPage++;
            }while (true);
            log.info(" 账户:{} 同步完成, 已完成账户{}/{}个, 计划{}个, 素材{}个",
                    accountId, i+1, metaAccountList.size(),  newPlanList.size(),  newMaterialList.size());
        }
        // 6.保存数据
        savePlanAndMaterialDateBase(metaPlanList,metaMaterialList,newPlanList,newMaterialList);

    };

    /**
     * 获取 本地推计划/广告 + 素材 元数据及属性值
     * @return
     */
    @Async
    @Transactional
    public void savePlanAndMaterialLocal() throws IOException, InterruptedException {
        // 1.获取 计划/素材 元模型
        List<MetamodelInfoEntity> modelList = metamodelInfoService.list();
        Long planModelId = modelList.stream().filter(model -> model.getModelCode().equals("plan")).toList().get(0).getId();
        Long materialModelId = modelList.stream().filter(model -> model.getModelCode().equals("material")).toList().get(0).getId();
        Long accountModelId = modelList.stream().filter(model -> model.getModelCode().equals("account")).toList().get(0).getId();
        // 2.获取 AD计划/素材/账户 元数据
        QueryWrapper qw = new QueryWrapper();
        qw.select(METADATA_INFO_ENTITY.ALL_COLUMNS).from(METADATA_INFO_ENTITY).as("meta").where(METADATA_INFO_ENTITY.DATA_TYPE.eq("LOCAL"));
        QueryWrapper accountQw = qw.clone().and(METADATA_INFO_ENTITY.MODEL_ID.eq(accountModelId)).and(column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.account_status'))").eq(AccountStatusEnum.STATUS_ENABLE.getCode())).and(METADATA_INFO_ENTITY.IS_DISABLE.eq(1));
        QueryWrapper planQw = qw.clone().and(METADATA_INFO_ENTITY.MODEL_ID.eq(planModelId));
        QueryWrapper materialQw = qw.clone().and(METADATA_INFO_ENTITY.MODEL_ID.eq(materialModelId));
        List<MetadataInfoEntity> metaAccountList = mapper.selectListByQuery(accountQw).stream().filter(meta->!meta.getAttributes().getString("agent_id").isEmpty()).toList();
        List<MetadataInfoEntity> metaPlanList = mapper.selectListByQuery(planQw);
        List<MetadataInfoEntity> metaMaterialList = mapper.selectListByQuery(materialQw);
        // 3.token
        List<TokenEntity> tokenList = tokenService.list();
        String adToken = tokenList.stream().filter(token-> token.getTokenType().equals("ad")).toList().get(0).getAccessToken();
        // 4.API
        String API_END_POINT = OceanADEnum.API_END_POINT;
        String API_LOCAL_NOR_AD_PATH = OceanADEnum.API_LOCAL_NOR_AD_PATH;
        String API_LOCAL_NOR_MATERIAL_PATH = OceanADEnum.API_LOCAL_NOR_MATERIAL_PATH;
        String API_LOCAL_MATERIAL_PATH = OceanADEnum.API_LOCAL_MATERIAL_PATH;

        Date now = new Date();
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(now);
        calendar.add(Calendar.DATE,  -10); // 30
        Date sevenDaysAgo = calendar.getTime();

        String norFiltering = String.format(
                "{\"promotion_modify_time_start\":\"%s\",\"promotion_modify_time_end\":\"%s\"}",
                sdf.format(sevenDaysAgo),   // 开始时间：7天前
                sdf.format(now)             // 结束时间：当前时间
        );

        String videoFiltering = String.format(
                "{\"start_time\":\"%s\",\"end_time\":\"%s\"}",
                sdf.format(sevenDaysAgo),   // 开始时间：7天前
                sdf.format(now)             // 结束时间：当前时间
        );

        List<MetadataInfoEntity> newPlanList = new ArrayList<>();
        List<MetadataInfoEntity> newMaterialList = new ArrayList<>();
        // 5.遍历账号数据
        for (int i = 0; i < metaAccountList.size(); i++) {
            MetadataInfoEntity metadataInfoEntity = metaAccountList.get(i);
            Long accountId = metadataInfoEntity.getId();
            JSONObject accountAttr = metadataInfoEntity.getAttributes();
            // 5.1 调用 本地推-标准-计划/素材列表 存储
            int page = 1;
            int pageSize = 100;
            do {
                // 分页调用广告接口
                String BODY = String.format("?local_account_id=%d&page=%d&page_size=%d&filtering=%s", accountId, page,pageSize,URLEncoder.encode(norFiltering, StandardCharsets.UTF_8));
                Request request = new Request.Builder()
                        .url(API_END_POINT + API_LOCAL_NOR_AD_PATH + BODY)
                        .method("GET", null)
                        .addHeader("Access-Token", adToken)
                        .build();
                Response response = client.newCall(request).execute();
                JSONObject result = JSONObject.parseObject(response.body().string());
                if (result.getInteger("code").equals(0)){
                    // 拆解data对象
                    JSONObject data = result.getJSONObject("data");
                    List<JSONObject> jsonObjectList = data.getList("promotion_list",JSONObject.class);
                    for (JSONObject jsonObject : jsonObjectList) {
                        MetadataInfoEntity planMetadata = new MetadataInfoEntity();
                        planMetadata.setId(jsonObject.getLong("promotion_id")); // 计划id
                        planMetadata.setParentId(jsonObject.getLong("local_account_id")); // 账户id
                        planMetadata.setModelId(planModelId); // 模型id
                        planMetadata.setParentModelId(accountModelId); // 父模型id
                        planMetadata.setDataType(metadataInfoEntity.getDataType()); // 数据类型

                        JSONObject planAttr = new JSONObject();
                        planAttr.put("promotion_name",jsonObject.getString("promotion_name"));
                        planAttr.put("promotion_create_time",jsonObject.getString("promotion_create_time"));
                        planAttr.put("promotion_modify_time",jsonObject.getString("promotion_modify_time"));
                        planAttr.put("account_id",accountId);
                        planMetadata = buildMetadataAttributes(planMetadata, planAttr);
                        newPlanList.add(planMetadata);

                        // 调用获取广告详情接口
                        String VIDEO_BODY = String.format("?local_account_id=%d&promotion_id=%d",accountId, planMetadata.getId());
                        Request videoRequest = new Request.Builder()
                                .url(API_END_POINT + API_LOCAL_NOR_MATERIAL_PATH + VIDEO_BODY)
                                .method("GET", null)
                                .addHeader("Access-Token", adToken)
                                .build();
                        do {
                            Response videoResponse = client.newCall(videoRequest).execute();
                            JSONObject videoResult = JSONObject.parseObject(videoResponse.body().string());
                            if (videoResult.getInteger("code").equals(0)){
                                JSONObject norVideoData = videoResult.getJSONObject("data");
                                List<JSONObject> norVideoList = norVideoData.getList("customer_material_list", JSONObject.class);
                                for (JSONObject material : norVideoList) {
                                    MetadataInfoEntity materialMetadata = new MetadataInfoEntity();
                                    JSONObject titleMaterial = material.getJSONObject("title_material");
                                    JSONObject videoMaterial = material.getJSONObject("video_material");

                                    materialMetadata.setParentId(planMetadata.getId()); // 计划id
                                    materialMetadata.setModelId(materialModelId);
                                    materialMetadata.setParentModelId(planMetadata.getModelId());
                                    materialMetadata.setDataType(metadataInfoEntity.getDataType());
                                    materialMetadata.setOnlySign(accountId+"_"+jsonObject.getLong("promotion_id")+"_"+videoMaterial.getLong("material_id"));

                                    JSONObject materialAttr = new JSONObject();
                                    materialAttr.put("video_id", videoMaterial.getString("video_id"));
                                    materialAttr.put("material_id", videoMaterial.getLong("material_id"));
                                    materialAttr.put("video_title", titleMaterial.getString("title")); // 视频标题
                                    materialAttr.put("material_type", MaterialTypeEnum.STAND.getCode()); // 标准
                                    materialAttr.put("plan_create_time", jsonObject.getString("promotion_create_time")); // 计划创建时间
                                    materialAttr.put("plan_name", jsonObject.getString("promotion_name")); // 计划名称
                                    materialAttr.put("plan_id", jsonObject.getLong("promotion_id")); // 计划id
                                    materialAttr.put("account_id", accountId); // 账户id
                                    materialAttr.put("account_name", accountAttr.getString("account_name")); // 账户名称
                                    materialAttr.put("advertiser_name", accountAttr.getString("advertiser_name")); // 广告主名称
                                    materialMetadata = buildMetadataAttributes(materialMetadata, materialAttr);
                                    newMaterialList.add(materialMetadata);
                                }
                                break;
                            }else {
                                log.warn("账户:" + accountId +"," + "分页:" + page + "," + "本地推 获取广告下素材列表接口 接口调用失败" + videoResult);
                                if (videoResult.getInteger("code").equals(40130) || videoResult.getInteger("code").equals(40100) || videoResult.getInteger("code").equals(40110)){
                                    Thread.sleep(RATE_LIMIT_SLEEP_MS);
                                }
                            }
                        }while (true);
                    }
                    if(jsonObjectList.size() < pageSize){
                        break;
                    }
                }else {
                    log.error("账户:" + accountId +"," + "分页:" + page + "," + "本地推 获取广告列表接口 调用异常" + result);
                    if (result.getInteger("code").equals(40130) || result.getInteger("code").equals(40100)){
                        Thread.sleep(RATE_LIMIT_SLEEP_MS);
                    }
                    if (result.getInteger("code").equals(40002) ){
                        break;
                    }
                    continue;
                }
                page++;
            }while (true);

            // 5.2 调用 本地推-素材库-素材列表 存储
            int libraryPage = 1;
            int libraryPageSize = 100;
            do {
                // 分页调用广告接口
                String BODY = String.format("?local_account_id=%d&page=%d&page_size=%d&filtering=%s", accountId, libraryPage , libraryPageSize,URLEncoder.encode(videoFiltering, StandardCharsets.UTF_8) );
                Request request = new Request.Builder()
                        .url(API_END_POINT + API_LOCAL_MATERIAL_PATH + BODY)
                        .method("GET", null)
                        .addHeader("Access-Token", adToken)
                        .build();
                Response response = client.newCall(request).execute();
                JSONObject result = JSONObject.parseObject(response.body().string());
                if (result.getInteger("code").equals(0)){
                    // 拆解data对象
                    JSONObject data = result.getJSONObject("data");
                    List<JSONObject> jsonObjectList = data.getList("video_list",JSONObject.class);
                    for (JSONObject jsonObject : jsonObjectList) {
                        MetadataInfoEntity materialMetadata = new MetadataInfoEntity();
                        if (jsonObject == null){
                            log.warn("账户:" + accountId +"," + "分页:" + page + "," + "错误:" + "素材列表为空");
                            continue;
                        }
                        materialMetadata.setParentId(accountId); // 计划id
                        materialMetadata.setModelId(materialModelId);
                        materialMetadata.setParentModelId(accountModelId);
                        materialMetadata.setDataType(metadataInfoEntity.getDataType());
                        materialMetadata.setOnlySign(accountId+"_"+jsonObject.getLong("material_id"));

                        JSONObject materialAttr = new JSONObject();
                        materialAttr.put("material_id",jsonObject.getLong("material_id"));
                        materialAttr.put("video_id",jsonObject.getString("video_id"));
                        materialAttr.put("material_name",jsonObject.getString("video_name"));
                        materialAttr.put("create_time",jsonObject.getString("create_time"));
                        materialAttr.put("material_type", MaterialTypeEnum.MATERIAL_LIBRARY.getCode()); // 素材库
                        materialAttr.put("account_id",accountId); // 账户id
                        materialAttr.put("account_name",accountAttr.getString("account_name")); // 账户名称
                        materialAttr.put("advertiser_name",accountAttr.getString("advertiser_name")); // 广告主名称
                        materialMetadata = buildMetadataAttributes(materialMetadata, materialAttr);
                        newMaterialList.add(materialMetadata);
                    }
                    if(jsonObjectList.size() < pageSize){
                        break;
                    }
                }else {
                    log.warn("账户:" + accountId +"," + "分页:" + page + "," + "本地推获取视频素材 接口调用失败"+result);
                    if (result.getInteger("code").equals(40130) || result.getInteger("code").equals(40100)){
                        Thread.sleep(RATE_LIMIT_SLEEP_MS);
                    }
                    if (result.getInteger("code").equals(40002) ){
                        break;
                    }
                    continue;
                }
                libraryPage++;
            }while (true);
            log.info(" 账户:{} 同步完成, 已完成账户{}/{}个, 计划{}个, 素材{}个",
                    accountId, i+1, metaAccountList.size(),  newPlanList.size(),  newMaterialList.size());
        }
        // 6.保存数据
        savePlanAndMaterialDateBase(metaPlanList,metaMaterialList,newPlanList,newMaterialList);

    };

    /**
     * 获取 千川计划/广告 + 素材 元数据及属性值
     * @return
     */
    @Async
    @Transactional
    public void savePlanAndMaterialQianchuan() throws IOException, InterruptedException {
        // 1.获取 计划/素材 元模型
        List<MetamodelInfoEntity> modelList = metamodelInfoService.list();
        Long planModelId = modelList.stream().filter(model -> model.getModelCode().equals("plan")).toList().get(0).getId();
        Long materialModelId = modelList.stream().filter(model -> model.getModelCode().equals("material")).toList().get(0).getId();
        Long accountModelId = modelList.stream().filter(model -> model.getModelCode().equals("account")).toList().get(0).getId();
        // 2.获取 AD计划/素材/账户 元数据
        QueryWrapper qw = new QueryWrapper();
        qw.select(METADATA_INFO_ENTITY.ALL_COLUMNS).from(METADATA_INFO_ENTITY).as("meta").where(METADATA_INFO_ENTITY.DATA_TYPE.eq("QIANCHUAN"));
        QueryWrapper accountQw = qw.clone().and(METADATA_INFO_ENTITY.MODEL_ID.eq(accountModelId)).and(column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.account_status'))").eq(AccountStatusEnum.STATUS_ENABLE.getCode()));
        QueryWrapper planQw = qw.clone().and(METADATA_INFO_ENTITY.MODEL_ID.eq(planModelId));
        QueryWrapper materialQw = qw.clone().and(METADATA_INFO_ENTITY.MODEL_ID.eq(materialModelId));
        List<MetadataInfoEntity> metaAccountList = mapper.selectListByQuery(accountQw).stream().filter(meta->!meta.getAttributes().getString("agent_id").isEmpty()).toList();
        List<MetadataInfoEntity> metaPlanList = mapper.selectListByQuery(planQw);
        List<MetadataInfoEntity> metaMaterialList = mapper.selectListByQuery(materialQw);
        // 3.token
        List<TokenEntity> tokenList = tokenService.list();
        String qianchuanToken = tokenList.stream().filter(token-> token.getTokenType().equals("qianchuan")).toList().get(0).getAccessToken();
        // 4.API
        String API_END_POINT = OceanQianChuanEnum.API_END_POINT;
        String API_UNI_AD_PATH = OceanQianChuanEnum.API_UNI_AD_PATH;
        String API_UNI_MATERIAL_PATH = OceanQianChuanEnum.API_UNI_MATERIAL_PATH;
        String API_NOR_AD_PATH = OceanQianChuanEnum.API_NOR_AD_PATH;
        String API_NOR_MATERIAL_PATH = OceanQianChuanEnum.API_NOR_MATERIAL_PATH;
        String API_MATERIAL_PATH = OceanQianChuanEnum.API_MATERIAL_PATH;
        // 4.1.常量
        List<String> marketingGoals = Arrays.asList("LIVE_PROM_GOODS",  "VIDEO_PROM_GOODS");
        LocalDateTime now = LocalDateTime.now();
        String nowTime = now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        LocalDateTime now180DaysAgo = now.minusDays(10);
        String now180DaysAgoTime = now180DaysAgo.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

        Date dateNow = new Date();
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(dateNow);
        calendar.add(Calendar.DATE,  -7); // 30
        Date sevenDaysAgo = calendar.getTime();

        String uniVideoFiltering = String.format(
                "{\"material_type\":\"VIDEO\",\"start_date\":\"%s\",\"end_date\":\"%s\"}",
                dateSdf.format(sevenDaysAgo),   // 开始时间：7天前
                dateSdf.format(dateNow)             // 结束时间：当前时间
        );

        String norVideoFiltering = String.format(
                "{\"material_type\":\"VIDEO\",\"having_cost\":\"ALL\",\"start_time\":\"%s\",\"end_time\":\"%s\"}",
                sdf.format(sevenDaysAgo),   // 开始时间：7天前
                sdf.format(dateNow)             // 结束时间：当前时间
        );

        String videoFiltering = String.format(
                "{\"start_time\":\"%s\",\"end_time\":\"%s\"}",
                dateSdf.format(sevenDaysAgo),   // 开始时间：7天前
                dateSdf.format(dateNow)             // 结束时间：当前时间
        );


        // URL 编码
        String encodedNowTime = nowTime
                .replace(" ", "%20")
                .replace(":", "%3A");
        String encoded180DaysAgoTime = now180DaysAgoTime
                .replace(" ", "%20")
                .replace(":", "%3A");
        String encodedFields = URLEncoder.encode("[]",  StandardCharsets.UTF_8);

        List<MetadataInfoEntity> newPlanList = new ArrayList<>();
        List<MetadataInfoEntity> newMaterialList = new ArrayList<>();
        // 5.遍历账号数据
        for (int i = 0; i < metaAccountList.size(); i++) {
            MetadataInfoEntity metadataInfoEntity = metaAccountList.get(i);
            Long accountId = metadataInfoEntity.getId();
            JSONObject accountAttr = metadataInfoEntity.getAttributes();
            // 5.1 调用 千川-全域-列表 存储素材/计划
            int page = 1;
            int pageSize = 100;
            for (String marketingGoal : marketingGoals) {
                do {
                    String BODY = "";
                    // 分页调用推广接口
                    if (marketingGoal.equals("VIDEO_PROM_GOODS")){
                        BODY = String.format("?advertiser_id=%d" +
                                        "&end_time=%s" +
                                        "&fields=%s" +
                                        "&marketing_goal=%s" +
                                        "&page=%d" +
                                        "&page_size=%d" +
                                        "&start_time=%s" +
                                        "&filtering=%s" ,  // URL 编码后的 JSON 过滤条件
                                accountId,
                                encodedNowTime, // end_time
                                encodedFields,  // fields=%5B%5D
                                marketingGoal,  // 选择第一个 marketing_goal（LIVE_PROM_GOODS）
                                page,
                                pageSize,
                                encoded180DaysAgoTime
                        );
                    }else {
                        BODY = String.format("?advertiser_id=%d" +
                                        "&end_time=%s" +
                                        "&fields=%s" +
                                        "&marketing_goal=%s" +
                                        "&page=%d" +
                                        "&page_size=%d" +
                                        "&start_time=%s",
                                accountId,
                                encodedNowTime, // end_time
                                encodedFields,  // fields=%5B%5D
                                marketingGoal,  // 选择第一个 marketing_goal（LIVE_PROM_GOODS）
                                page,
                                pageSize,
                                encoded180DaysAgoTime
                        );
                    }

                    Request request = new Request.Builder()
                            .url(API_END_POINT + API_UNI_AD_PATH + BODY)
                            .method("GET", null)
                            .addHeader("Access-Token", qianchuanToken)
                            .build();
                    Response response = client.newCall(request).execute();
                    JSONObject result = JSONObject.parseObject(response.body().string());
                    if (result.getInteger("code").equals(0)) {
                        JSONObject data = result.getJSONObject("data");
                        List<JSONObject> jsonObjectList = data.getList("ad_list", JSONObject.class);
                        if (jsonObjectList == null || jsonObjectList.size() == 0) {
                            log.warn("账户:" + accountId +"," + "分页:" + page + ",计划列表为空");
                            break;
                        }
                        for (JSONObject jsonObject : jsonObjectList) {
                            MetadataInfoEntity planMetadata = new MetadataInfoEntity();
                            JSONObject adInfo = jsonObject.getJSONObject("ad_info");

                            planMetadata.setId(adInfo.getLong("id")); // 计划id
                            planMetadata.setParentId(accountId); // 账户id
                            planMetadata.setModelId(planModelId); // 模型id
                            planMetadata.setParentModelId(accountModelId); // 父模型id
                            planMetadata.setDataType(metadataInfoEntity.getDataType()); // 数据类型

                            JSONObject planAttr = new JSONObject();
                            planAttr.put("promotion_name", adInfo.getString("name"));
                            planAttr.put("promotion_create_time", adInfo.getString("create_time"));
                            planAttr.put("promotion_modify_time", adInfo.getString("modify_time"));
                            planAttr.put("account_id",accountId);
                            planMetadata = buildMetadataAttributes(planMetadata, planAttr);
                            newPlanList.add(planMetadata);


                            int uniVideoPage = 1;
                            int uniVideoPageSize = 100;
                            do {
                                // 千川视频需要重新调获取素材接口
                                String VIDEO_BODY = String.format(
                                        "?ad_id=%d" +
                                                "&advertiser_id=%d" +
                                                "&filtering=%s" +  // URL 编码后的 JSON 过滤条件
                                                "&page=%d" +
                                                "&page_size=%d",
                                        planMetadata.getId(),  // ad_id
                                        accountId,  // advertiser_id
                                        URLEncoder.encode(uniVideoFiltering, StandardCharsets.UTF_8),  // filtering
                                        uniVideoPage,
                                        uniVideoPageSize
                                );

                                Request videoRequest = new Request.Builder()
                                        .url(API_END_POINT + API_UNI_MATERIAL_PATH + VIDEO_BODY)
                                        .method("GET", null)
                                        .addHeader("Access-Token", qianchuanToken)
                                        .build();
                                Response videoResponse = client.newCall(videoRequest).execute();
                                JSONObject videoResult = JSONObject.parseObject(videoResponse.body().string());
                                if (videoResult.getInteger("code").equals(0)) {
                                    JSONObject uniVideoData = videoResult.getJSONObject("data");
                                    List<JSONObject> uniVideoList = uniVideoData.getList("ad_material_infos", JSONObject.class);
                                    if (uniVideoList == null) {
                                        break;
                                    }
                                    for (JSONObject material : uniVideoList) {
                                        MetadataInfoEntity materialMetadata = new MetadataInfoEntity();
                                        JSONObject materialInfo = material.getJSONObject("material_info");
                                        if (materialInfo == null) {
                                            continue;
                                        }
                                        JSONObject videoMaterial = materialInfo.getJSONObject("video_material");
                                        if (videoMaterial == null) {
                                            continue;
                                        }
                                        materialMetadata.setParentId(planMetadata.getId()); // 计划id
                                        materialMetadata.setModelId(materialModelId);
                                        materialMetadata.setParentModelId(planMetadata.getModelId());
                                        materialMetadata.setDataType(metadataInfoEntity.getDataType());
                                        materialMetadata.setOnlySign(accountId+"_"+adInfo.getLong("id")+"_"+videoMaterial.getLong("material_id"));

                                        JSONObject materialAttr = new JSONObject();
                                        materialAttr.put("video_id", videoMaterial.getString("video_id"));
                                        materialAttr.put("material_id", videoMaterial.getLong("material_id"));
                                        materialAttr.put("material_type", MaterialTypeEnum.UNI_PROM.getCode()); // 全域
                                        materialAttr.put("marketing_target", adInfo.getString("marketing_goal")); // 营销目标
                                        materialAttr.put("plan_create_time", adInfo.getString("create_time")); // 计划创建时间
                                        materialAttr.put("plan_name", adInfo.getString("name")); // 计划名称
                                        materialAttr.put("plan_id", adInfo.getLong("id")); // 计划id
                                        materialAttr.put("account_id", accountId); // 账户id
                                        materialAttr.put("account_name", accountAttr.getString("account_name")); // 账户名称
                                        materialAttr.put("advertiser_name", accountAttr.getString("advertiser_name")); // 广告主名称
                                        materialMetadata = buildMetadataAttributes(materialMetadata, materialAttr);
                                        newMaterialList.add(materialMetadata);
                                    }
                                    if (uniVideoList.size() < uniVideoPageSize) {
                                        break;
                                    }

                                } else {
                                    log.warn("账户:" + accountId + "," + "分页:" + page + "," + "千川全域计划获取素材接口调用失败" + videoResult);
                                    if (videoResult.getInteger("code").equals(40130) || videoResult.getInteger("code").equals(40100)) {
                                        Thread.sleep(RATE_LIMIT_SLEEP_MS);
                                    }
                                    continue;
                                }

                                uniVideoPage++;
                            } while (true);
                        }
                        if(jsonObjectList.size() < pageSize){
                            break;
                        }
                    } else {
                        log.warn("账户:" + accountId + "," + "分页:" + page + "," + "千川全域获取接口调用失败" + result);
                        if (result.getInteger("code").equals(40130) || result.getInteger("code").equals(40100)){
                            Thread.sleep(RATE_LIMIT_SLEEP_MS);
                        }
                        if (result.getInteger("code").equals(40002) ){
                            break;
                        }
                        if (result.getInteger("code").equals(40000) ){
                            break;
                        }
                        continue;
                    }
                    page++;
                } while (true);
            }

            // 5.2 调用 千川-标准-列表 存储素材/计划
            int norPlanPage = 1;
            int norPlanPageSize = 200;
            for (String marketingGoal : marketingGoals) {
                do {
                    // 分页调用推广接口
                    // 构造 filtering JSON 并 URL 编码
                    String filteringJson = String.format("{\"marketing_goal\":\"%s\",\"ad_create_start_date\":\"%s\",\"ad_create_end_date\":\"%s\"}",
                            marketingGoal, dateSdf.format(sevenDaysAgo), dateSdf.format(dateNow) );
                    String encodedFiltering = URLEncoder.encode(filteringJson,  StandardCharsets.UTF_8);
                    // 格式化 URL
                    String BODY = String.format(
                            "?advertiser_id=%d" +
                                    "&filtering=%s" +
                                    "&page=%d" +
                                    "&page_size=%d",
                            accountId,
                            encodedFiltering,
                            norPlanPage,
                            norPlanPageSize
                    );
                    Request request = new Request.Builder()
                            .url(API_END_POINT + API_NOR_AD_PATH + BODY)
                            .method("GET", null)
                            .addHeader("Access-Token", qianchuanToken)
                            .build();
                    Response response = client.newCall(request).execute();
                    JSONObject result = JSONObject.parseObject(response.body().string());
                    if (result.getInteger("code").equals(0)) {
                        JSONObject data = result.getJSONObject("data");
                        List<JSONObject> jsonObjectList = data.getList("list", JSONObject.class);
                        for (JSONObject jsonObject : jsonObjectList) {
                            MetadataInfoEntity planMetadata = new MetadataInfoEntity();

                            planMetadata.setId(jsonObject.getLong("ad_id")); // 计划id
                            planMetadata.setParentId(accountId); // 账户id
                            planMetadata.setModelId(planModelId); // 模型id
                            planMetadata.setParentModelId(accountModelId); // 父模型id
                            planMetadata.setDataType(metadataInfoEntity.getDataType()); // 数据类型

                            JSONObject planAttr = new JSONObject();
                            planAttr.put("promotion_name", jsonObject.getString("name"));
                            planAttr.put("promotion_create_time", jsonObject.getString("ad_create_time"));
                            planAttr.put("promotion_modify_time", jsonObject.getString("ad_modify_time"));
                            planAttr.put("account_id",accountId);
                            planMetadata = buildMetadataAttributes(planMetadata, planAttr);
                            newPlanList.add(planMetadata);

                            int norVideoPage = 1;
                            int norVideoPageSize = 100;
                            do {
                                // 千川视频需要重新调获取素材接口
                                String VIDEO_BODY = String.format(
                                        "?ad_id=%d" +
                                                "&advertiser_id=%d" +
                                                "&filtering=%s" +  // URL 编码后的 JSON 过滤条件
                                                "&page=%d" +
                                                "&page_size=%d",
                                        planMetadata.getId(),  // ad_id
                                        accountId,  // advertiser_id
                                        URLEncoder.encode(norVideoFiltering, StandardCharsets.UTF_8),  // filtering
                                        norVideoPage,
                                        norVideoPageSize
                                );
                                Request videoRequest = new Request.Builder()
                                        .url(API_END_POINT + API_NOR_MATERIAL_PATH + VIDEO_BODY)
                                        .method("GET", null)
                                        .addHeader("Access-Token", qianchuanToken)
                                        .build();
                                Response videoResponse = client.newCall(videoRequest).execute();
                                JSONObject videoResult = JSONObject.parseObject(videoResponse.body().string());
                                if (videoResult.getInteger("code").equals(0)) {
                                    JSONObject norVideoData = videoResult.getJSONObject("data");
                                    List<JSONObject> norVideoList = norVideoData.getList("ad_material_infos", JSONObject.class);
                                    if (norVideoList == null){
                                        break;
                                    }
                                    for (JSONObject material : norVideoList) {
                                        MetadataInfoEntity materialMetadata = new MetadataInfoEntity();
                                        JSONObject materialInfo = material.getJSONObject("material_info");
                                        if (materialInfo == null) {
                                            continue;
                                        }
                                        JSONObject videoMaterial = materialInfo.getJSONObject("video_material");
                                        if (videoMaterial == null) {
                                            continue;
                                        }
                                        materialMetadata.setParentId(planMetadata.getId()); // 计划id
                                        materialMetadata.setModelId(materialModelId);
                                        materialMetadata.setParentModelId(planMetadata.getModelId());
                                        materialMetadata.setDataType(metadataInfoEntity.getDataType());
                                        materialMetadata.setOnlySign(accountId+"_"+jsonObject.getLong("ad_id")+"_"+videoMaterial.getLong("material_id"));

                                        JSONObject materialAttr = new JSONObject();
                                        materialAttr.put("video_id", videoMaterial.getString("video_id"));
                                        materialAttr.put("material_id", videoMaterial.getLong("material_id"));
                                        materialAttr.put("material_type", MaterialTypeEnum.STAND.getCode()); // 标准
                                        materialAttr.put("marketing_target", jsonObject.getString("marketing_goal")); // 营销目标
                                        materialAttr.put("plan_create_time", jsonObject.getString("ad_create_time")); // 计划创建时间
                                        materialAttr.put("plan_name", jsonObject.getString("name")); // 计划名称
                                        materialAttr.put("plan_id", jsonObject.getLong("ad_id")); // 计划id
                                        materialAttr.put("account_id", accountId); // 账户id
                                        materialAttr.put("account_name", accountAttr.getString("account_name")); // 账户名称
                                        materialAttr.put("advertiser_name", accountAttr.getString("advertiser_name")); // 广告主名称
                                        materialMetadata = buildMetadataAttributes(materialMetadata, materialAttr);
                                        newMaterialList.add(materialMetadata);
                                    }
                                    if(norVideoPage >= 100){
                                        break;
                                    }
                                    if (norVideoList.size() < norVideoPageSize) {
                                        break;
                                    }
                                } else {
                                    log.warn("账户:" + accountId + "," + "广告:" + planMetadata.getId() + "," + "千川标准计划获取素材接口调用失败" + videoResult);
                                    if (videoResult.getInteger("code").equals(40130) || videoResult.getInteger("code").equals(40100) || videoResult.getInteger("code").equals(40110)) {
                                        Thread.sleep(RATE_LIMIT_SLEEP_MS);
                                    }
                                    continue;
                                }

                                norVideoPage++;
                            } while (true);
                        }
                        if(jsonObjectList.size() < pageSize){
                            break;
                        }
                    } else {
                        log.warn("账户:" + accountId + "," + "分页:" + page + "," + "千川标准接口调用失败" + result);
                        if (result.getInteger("code").equals(40130) || result.getInteger("code").equals(40100)){
                            Thread.sleep(RATE_LIMIT_SLEEP_MS);
                        }
                        if (result.getInteger("code").equals(40002) ){
                            break;
                        }
                        continue;
                    }
                    norPlanPage++;
                } while (true);
            }

            // 5.3 调用 千川-素材库-列表 存储素材/计划
            int libraryPage = 1;
            int libraryPageSize = 100;
            do {
                // 分页调用广告接口
                String BODY = String.format("?advertiser_id=%d&page=%d&page_size=%d&filtering=%s", accountId, libraryPage , libraryPageSize,URLEncoder.encode(videoFiltering, StandardCharsets.UTF_8) );
                Request request = new Request.Builder()
                        .url(API_END_POINT + API_MATERIAL_PATH + BODY)
                        .method("GET", null)
                        .addHeader("Access-Token", qianchuanToken)
                        .build();
                Response response = client.newCall(request).execute();
                JSONObject result = JSONObject.parseObject(response.body().string());
                if (result.getInteger("code").equals(0)){
                    // 拆解data对象
                    JSONObject data = result.getJSONObject("data");
                    if (data == null){
                        break;
                    }
                    List<JSONObject> jsonObjectList = data.getList("list",JSONObject.class);
                    if (jsonObjectList == null || jsonObjectList.size() == 0) {
                        break;
                    }
                    for (JSONObject jsonObject : jsonObjectList) {
                        MetadataInfoEntity materialMetadata = new MetadataInfoEntity();
                        if (jsonObject == null){
                            log.warn("账户:" + accountId +"," + "分页:" + page + "," + "错误:" + "素材列表为空");
                            continue;
                        }

//                        materialMetadata.setId(jsonObject.getLong("material_id")); // 素材id
                        materialMetadata.setParentId(accountId); // 账户id
                        materialMetadata.setModelId(materialModelId);
                        materialMetadata.setDataType(metadataInfoEntity.getDataType());
                        materialMetadata.setParentModelId(accountModelId);
                        materialMetadata.setOnlySign(accountId+"_"+jsonObject.getLong("material_id"));

                        JSONObject materialAttr = new JSONObject();
                        materialAttr.put("material_id",jsonObject.getLong("material_id"));
                        materialAttr.put("video_id",jsonObject.getString("id"));
                        materialAttr.put("material_name",jsonObject.getString("filename"));
                        materialAttr.put("create_time",jsonObject.getString("create_time"));
                        materialAttr.put("material_type", MaterialTypeEnum.MATERIAL_LIBRARY.getCode()); // 素材库
                        materialAttr.put("account_id",accountId); // 账户id
                        materialAttr.put("account_name",accountAttr.getString("account_name")); // 账户名称
                        materialAttr.put("advertiser_name",accountAttr.getString("advertiser_name")); // 广告主名称
                        materialMetadata = buildMetadataAttributes(materialMetadata, materialAttr);
                        newMaterialList.add(materialMetadata);
                    }
                    if(libraryPage >= 100){
                        break;
                    }
                    if(jsonObjectList.size() < pageSize){
                        break;
                    }
                }else {
                    log.warn("账户:" + accountId +"," + "分页:" + page + "," + "千川获取素材库 接口调用失败"+result);
                    if (result.getInteger("code").equals(40130) || result.getInteger("code").equals(40100)){
                        Thread.sleep(RATE_LIMIT_SLEEP_MS);
                    }
                    continue;
                }
                libraryPage++;
            }while (true);

            log.info(" 账户:{} 同步完成, 已完成账户{}/{}个, 计划{}个, 素材{}个",
                    accountId, i+1, metaAccountList.size(),  newPlanList.size(),  newMaterialList.size());
        }
        // 6.保存数据
        savePlanAndMaterialDateBase(metaPlanList,metaMaterialList,newPlanList,newMaterialList);

    };

    /**
     * 获取 代理商素材库计划/广告 + 素材 元数据及属性值
     * @return
     */
    @Async
    @Transactional
    public void savePlanAndMaterialAgent() throws IOException, InterruptedException {
        // 1.获取 计划/素材 元模型
        List<MetamodelInfoEntity> modelList = metamodelInfoService.list();
        Long materialModelId = modelList.stream().filter(model -> model.getModelCode().equals("material")).toList().get(0).getId();
        // 2.获取 AD计划/素材/账户 元数据
        QueryWrapper qw = new QueryWrapper();
        qw.select(METADATA_INFO_ENTITY.ALL_COLUMNS).from(METADATA_INFO_ENTITY).as("meta")
                .where(METADATA_INFO_ENTITY.DATA_TYPE.eq("AGENT"))
                .and(METADATA_INFO_ENTITY.MODEL_ID.eq(materialModelId));
        List<MetadataInfoEntity> metaMaterialList = mapper.selectListByQuery(qw);
        // 3.token
        List<TokenEntity> tokenList = tokenService.list();
        String qianchuanToken = tokenList.stream().filter(token-> token.getTokenType().equals("qianchuan")).toList().get(0).getAccessToken();
        // 4.API / 常量
        Long AGENT_MATERIAL_ID = OceanQianChuanEnum.AGENT_MATERIAL_ID;
        Long AGENT_ACCOUNT_SUBMIT_MATERIAL_ID = OceanQianChuanEnum.AGENT_ACCOUNT_SUBMIT_MATERIAL_ID;
        String API_END_POINT = OceanQianChuanEnum.API_END_POINT;
        String API_AGENT_MATERIAL_PATH = OceanQianChuanEnum.API_AGENT_MATERIAL_PATH;
        LocalDate today = LocalDate.now();
        LocalDate thirtyDaysAgo = today.minusDays(30);
        DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        String startTime = thirtyDaysAgo.format(dateFormatter);  // 30天前
        String endTime = today.format(dateFormatter);            // 当天
        String filtering = String.format(
                "{\"start_time\":\"%s\",\"end_time\":\"%s\"}",
                startTime,
                endTime
        );
        String encodedFiltering = URLEncoder.encode(filtering,  StandardCharsets.UTF_8.name());
        // 4.1 投放的广告主数据
        MetadataInfoEntity accountMeta = mapper.selectOneById(AGENT_ACCOUNT_SUBMIT_MATERIAL_ID);
        JSONObject accountAttr = accountMeta.getAttributes();

        List<MetadataInfoEntity> newMaterialList = new ArrayList<>();
        int page = 1;
        int pageSize = 20;
        do {
            String BODY = String.format(
                    "?agent_id=%d" +
                            "&filtering=%s" +
                            "&page=%d" +
                            "&page_size=%d",
                    AGENT_MATERIAL_ID,
                    encodedFiltering,
                    page,
                    pageSize
            );
            Request request = new Request.Builder()
                    .url(API_END_POINT + API_AGENT_MATERIAL_PATH + BODY)
                    .method("GET", null)
                    .addHeader("Access-Token", qianchuanToken)
                    .build();
            Response response = client.newCall(request).execute();
            JSONObject result = JSONObject.parseObject(response.body().string());
            if (result.getInteger("code").equals(0)){
                JSONObject data = result.getJSONObject("data");
                List<JSONObject> jsonObjectList = data.getList("list",JSONObject.class);
                for (JSONObject jsonObject : jsonObjectList) {
                    MetadataInfoEntity materialMetadata = new MetadataInfoEntity();
                    if (jsonObject == null){
                        log.warn("代理商:" + AGENT_MATERIAL_ID +"," + "分页:" + page + "," + "错误:" + "素材数据为空");
                        continue;
                    }
                    materialMetadata.setParentId(AGENT_MATERIAL_ID); // 计划id
                    materialMetadata.setModelId(materialModelId);
                    materialMetadata.setDataType("AGENT");
                    materialMetadata.setOnlySign(jsonObject.getString("id"));

                    JSONObject materialAttr = new JSONObject();
                    materialAttr.put("video_id",jsonObject.getString("id"));
                    materialAttr.put("material_name",jsonObject.getString("filename"));
                    materialAttr.put("create_time",jsonObject.getString("create_time"));
                    materialAttr.put("material_type", MaterialTypeEnum.MATERIAL_LIBRARY.getCode()); // 素材库
                    materialAttr.put("account_id",AGENT_ACCOUNT_SUBMIT_MATERIAL_ID); // 账户id
                    materialAttr.put("account_name",accountAttr.getString("account_name")); // 账户名称
                    materialAttr.put("advertiser_name",accountAttr.getString("advertiser_name")); // 广告主名称
                    materialMetadata = buildMetadataAttributes(materialMetadata, materialAttr);
                    newMaterialList.add(materialMetadata);

                }
                if(jsonObjectList.size() < pageSize){
                    break;
                }
            }else {
                log.warn("代理商:" + AGENT_MATERIAL_ID +"," + "分页:" + page + "," + "代理商获取素材接口调用失败:"+result);
                if (result.getInteger("code").equals(40130) || result.getInteger("code").equals(40100)){
                    Thread.sleep(RATE_LIMIT_SLEEP_MS);
                }
                continue;
            }
            log.info(" 代理商:{} 同步完成, 素材{}个",
                    AGENT_ACCOUNT_SUBMIT_MATERIAL_ID, newMaterialList.size());
            page++;
        }while (true);
        // 6.保存数据
        List<String> videoIdList = metaMaterialList.stream().map(meta->meta.getOnlySign()).toList();
        List<MetadataInfoEntity> addList = newMaterialList.stream()
                .filter(material->!videoIdList.contains(material.getOnlySign())).toList();
        if (addList.size() > 0){
            saveBatch(addList,1000);
            List<RiskControlInfoEntity> riskList = new ArrayList<>();
            for (MetadataInfoEntity meta : addList) {
                RiskControlInfoEntity risk = new RiskControlInfoEntity();
                JSONObject metaAttr = meta.getAttributes();
                risk.setMaterialId(metaAttr.getLong("material_id"));
                risk.setPlanId(metaAttr.getLong("plan_id"));
                risk.setVideoId(metaAttr.getString("video_id"));
                risk.setAccountId(metaAttr.getLong("account_id"));
                risk.setAccountType(meta.getDataType());
                risk.setAttributes(meta.getAttributes()); // 属性值复制
                risk.setForeignKey(meta.getId());
                risk.setHistoricalData(1);
                riskList.add(risk);
            }
            if (riskList.size() > 0){
                riskControlInfoService.saveBatch(riskList,1000);
            }
        }

    };

    /**
     * 临时 同步风控数据
     * @return
     */
    @Async
    @Transactional
    public void syncRickData() throws IOException, InterruptedException {
        // 1.获取 全量素材
        List<MetadataInfoEntity> materialList = list(
                new QueryWrapper().create()
                        .eq(MetadataInfoEntity::getModelId, "75958206486000110")
        );
        List<RiskControlInfoEntity> riskList = new ArrayList<>();
        for (MetadataInfoEntity meta : materialList) {
            RiskControlInfoEntity risk = new RiskControlInfoEntity();
            JSONObject metaAttr = meta.getAttributes();
            risk.setMaterialId(metaAttr.getLong("material_id"));
            risk.setVideoId(metaAttr.getString("video_id"));
            risk.setAccountId(metaAttr.getLong("account_id"));
            risk.setAccountType(metaAttr.getString("account_type"));
            riskList.add(risk);
        }
        if (riskList.size() > 0){
            riskControlInfoService.saveBatch(riskList,1000);
        }

    };

    /**
     * 临时 同步剔除数据
     * @return
     */
    @Async
    @Transactional
    public void updateTichu() throws IOException, InterruptedException {
        // 1.获取广告主
        List<MetadataInfoEntity> advertiserList = list(
                new QueryWrapper().create()
                        .eq(MetadataInfoEntity::getModelId, "75958155751000145")
        );
        List<String> isBrand = mapper.updateTichu();
        advertiserList.forEach(advertiser->{
            String name = advertiser.getAttributes().getString("advertiser_name");
            JSONObject advertiserAttr = advertiser.getAttributes();
            if (isBrand.contains(name)){
                advertiserAttr.put("is_brand","1");
            }else {
                advertiserAttr.put("is_brand","0");
            }
            advertiser.setAttributes(advertiserAttr);
        });
        updateBatch(advertiserList);

    };


    /**
     * 临时 同步历史消耗
     * @return
     */
    @Async
    @Transactional
    public void updateCost() throws IOException, InterruptedException {
        // 1.获取广告主
        List<JSONObject> objectList = mapper.selectCost();
        List<AccountMonitorEntity> accountMonitorList = new ArrayList<>();

        for (JSONObject object : objectList) {
            AccountMonitorEntity accountMonitor = new AccountMonitorEntity();
            accountMonitor.setAccountId(object.getLong("广告主id"));
            Date utilDate = object.getDate("日期");  // java.util.Date

            java.sql.Date sqlDate = new java.sql.Date(utilDate.getTime()); // 正确方式

            LocalDate localDate = sqlDate.toLocalDate();  // 转 LocalDate

            accountMonitor.setGetDate(localDate);

            accountMonitor.setOperationTag(object.getString("报备标签"));
            accountMonitor.setMonthFirstShowTag(object.getString("第一次系统标签"));
            accountMonitor.setShowTag(object.getString("预结算标签"));

            accountMonitor.setYesCashCostAll(object.getDouble("总消耗"));
            accountMonitor.setL1dPerformanceCost(object.getDouble("总消耗"));

            accountMonitor.setFirstClass(object.getString("一级行业"));
            accountMonitor.setSecondClass(object.getString("二级行业"));
            accountMonitorList.add(accountMonitor);
        }
        accountMonitorMapper.insertBatch(accountMonitorList);

    };


    public static String toHalfWidth(String s) {
        StringBuilder sb = new StringBuilder();
        for (char ch : s.toCharArray()) {
            int code = ch;
            if (code == 12288) code = 32;
            else if (code >= 65281 && code <= 65374) code -= 65248;
            sb.append((char) code);
        }
        return sb.toString();
    }


    private String buildBrandPayload(String name) {
        // TODO: 这里粘贴你自己的 JSON 模板
        // 使用 .formatted(name) 替换 %s
        return """
                {
                                         "version": 4,
                                         "metaData": {
                                            "appId": 1002347
                                         },
                                         "reportId": 121821,
                                         "dataSourceId": 240,
                                         "query": {
                                            "dataSetId": 1648410,
                                            "dataSetIdList": [
                                               1648410
                                            ],
                                            "fabricBlendingModelInfo": {},
                                            "transform": {
                                               "type": "table"
                                            },
                                            "groupByIdList": [
                                               "1700027636572",
                                               "1700027636570",
                                               "1700027636709",
                                               "1700031768122"
                                            ],
                                            "selectIdList": [],
                                            "fillDateTimeList": [],
                                            "locations": {
                                               "dimensions": [
                                                  "1700027636572",
                                                  "1700027636570",
                                                  "1700027636709",
                                                  "1700031768122"
                                               ],
                                               "rows": [],
                                               "columns": [],
                                               "tooltips": []
                                            },
                                            "dimMetList": [],
                                            "whereList": [
                                               {
                                                  "name": "资质-半角",
                                                  "id": "1700027636572",
                                                  "preRelation": "and",
                                                  "uniqueId": 251118131604005,
                                                  "op": "like",
                                                  "val": ["%s"],
                                                  "valOption": {
                                                     "fuzzyLikePattern": "Accurate"
                                                  },
                                                  "option": {
                                                     "isReportFilter": false,
                                                     "isWhereInAggr": false,
                                                     "filterPattern": "Condition"
                                                  }
                                               },
                                               {
                                                  "name": "日期分区",
                                                  "id": "1700027636685",
                                                  "preRelation": "and",
                                                  "uniqueId": 251118131604006,
                                                  "op": "lastSync",
                                                  "val": [
                                                     1
                                                  ],
                                                  "valOption": {
                                                     "anchorOffset": 0,
                                                     "datetimeUnit": "day",
                                                     "hourSharp": true
                                                  },
                                                  "option": {
                                                     "isReportFilter": false,
                                                     "isWhereInAggr": false,
                                                     "dateMode": "relative"
                                                  }
                                               }
                                            ],
                                            "periodCompare": [],
                                            "calculation": {
                                               "trendTable": {}
                                            },
                                            "limit": 1000,
                                            "pagination": {
                                               "size": 1000,
                                               "offset": 0
                                            },
                                            "sort": {
                                               "type": "sort",
                                               "orderByList": [
                                                  {
                                                     "depend": "1700027636572",
                                                     "id": "1700027636572",
                                                     "order": "asc",
                                                     "uniqueId": 8492020058800387,
                                                     "dependUniqueId": 8492020058800387
                                                  }
                                               ]
                                            },
                                            "topN": {
                                               "orderByList": [
                                                  {
                                                     "manualSortList": [],
                                                     "measure": "1700027636572",
                                                     "dimensions": [],
                                                     "order": "asc",
                                                     "measureUniqueId": 8492020058800387,
                                                     "dimensionsUniqueId": []
                                                  }
                                               ],
                                               "type": "by_result",
                                               "limitUnit": "rows",
                                               "limit": 1,
                                               "dimensions": [],
                                               "orderByListState": [
                                                  {
                                                     "manualSortList": [],
                                                     "measure": "1700027636572",
                                                     "dimensions": [],
                                                     "order": "asc",
                                                     "measureUniqueId": 8492020058800387,
                                                     "dimensionsUniqueId": []
                                                  }
                                               ]
                                            },
                                            "paramList": [],
                                            "cache": {
                                               "enable": true,
                                               "expire": null
                                            },
                                            "enableNullJoin": false,
                                            "hasDynamicField": false,
                                            "isFirstScreen": true,
                                            "realMetricTableRouteConfig": {
                                               "isRealMetricQuery": false
                                            },
                                            "fabricModelInfo": {},
                                            "extendQuery": []
                                         },
                                         "schema": {
                                            "colors": [],
                                            "rows": [],
                                            "reportFilterConfig": {
                                               "structType": "LeftRight",
                                               "layoutSize": "Normal"
                                            },
                                            "dimensions": [
                                               {
                                                  "roleType": 0,
                                                  "index": 0,
                                                  "format": {
                                                     "displayName": "客户",
                                                     "contentType": "link"
                                                  },
                                                  "aggrConf": {},
                                                  "id": "1700027636572",
                                                  "dimMetId": 1700027636572,
                                                  "location": "dimensions",
                                                  "uniqueId": 8492020058800387,
                                                  "aeolusExpr": "`资质-半角`",
                                                  "originId": "1700027636572",
                                                  "euclidData": {
                                                     "columnName": "column2",
                                                     "euclidPillId": "1322453",
                                                     "olapType": 2,
                                                     "isAdvance": false
                                                  }
                                               },
                                               {
                                                  "roleType": 0,
                                                  "index": 1,
                                                  "format": {
                                                     "displayName": "集团",
                                                     "contentType": "link"
                                                  },
                                                  "aggrConf": {},
                                                  "id": "1700027636570",
                                                  "dimMetId": 1700027636570,
                                                  "location": "dimensions",
                                                  "uniqueId": 3970232565837417,
                                                  "aeolusExpr": "`集团`",
                                                  "originId": "1700027636570",
                                                  "euclidData": {
                                                     "columnName": "column0",
                                                     "euclidPillId": "1322451",
                                                     "olapType": 2,
                                                     "isAdvance": false
                                                  }
                                               },
                                               {
                                                  "roleType": 0,
                                                  "index": 2,
                                                  "format": {
                                                     "displayName": "是否品牌客户",
                                                     "contentType": "link"
                                                  },
                                                  "aggrConf": {},
                                                  "id": "1700027636709",
                                                  "dimMetId": 1700027636709,
                                                  "location": "dimensions",
                                                  "uniqueId": 4745386567612853,
                                                  "aeolusExpr": "case when char_length(`集团`) > 0 then '是'\\nelse ''\\nend",
                                                  "originId": "1700027636709",
                                                  "euclidData": {
                                                     "columnName": "if_brand_1538981",
                                                     "euclidPillId": "745523",
                                                     "olapType": 2,
                                                     "isAdvance": false
                                                  }
                                               },
                                               {
                                                  "roleType": 0,
                                                  "index": 3,
                                                  "format": {
                                                     "contentType": "link"
                                                  },
                                                  "aggrConf": {},
                                                  "dimMetId": 1700031768122,
                                                  "location": "dimensions",
                                                  "uniqueId": 230303140933023,
                                                  "id": "1700031768122",
                                                  "originId": "1700031768122"
                                               }
                                            ],
                                            "parameters": [],
                                            "whiteList": [],
                                            "cache": {
                                                "enable": true,
                                                "expire": null
                                            },
                                            "details": [],
                                            "extensions": {
                                               "data": {},
                                               "list": [],
                                               "protocolVersion": 1
                                            },
                                            "columns": [],
                                            "sort": {
                                               "orderByList": [
                                                  {
                                                     "depend": "1700027636572",
                                                     "id": "1700027636572",
                                                     "order": "asc",
                                                     "uniqueId": 8492020058800387,
                                                     "dependUniqueId": 8492020058800387
                                                  }
                                               ],
                                               "type": "sort",
                                               "orderByListState": [
                                                  {
                                                     "depend": "1700027636572",
                                                     "id": "1700027636572",
                                                     "order": "asc",
                                                     "uniqueId": 8492020058800387,
                                                     "dependUniqueId": 8492020058800387
                                                  }
                                               ]
                                            },
                                            "whereList": [
                                               {
                                                  "uniqueId": 251118131604005,
                                                  "id": "1700027636572",
                                                  "location": "whereList",
                                                  "dimMetId": 1700027636572,
                                                  "originId": "1700027636572",
                                                  "roleType": 0,
                                                  "aggrConf": {},
                                                  "format": {
                                                     "contentType": "link"
                                                  },
                                                  "isMetric": false,
                                                  "preRelation": "and",
                                                  "filter": {
                                                     "op": "like",
                                                     "val": [""],
                                                     "valOption": {
                                                        "fuzzyLikePattern": "Accurate"
                                                     },
                                                     "option": {
                                                        "isReportFilter": false,
                                                        "isWhereInAggr": false,
                                                        "filterPattern": "Condition"
                                                     }
                                                  },
                                                  "name": "资质-半角",
                                                  "dataSetId": 1648410,
                                                  "subFilterIds": [],
                                                  "index": 0,
                                                  "showEditComponent": false
                                               },
                                               {
                                                  "uniqueId": 251118131604006,
                                                  "id": "1700027636685",
                                                  "location": "whereList",
                                                  "dimMetId": 1700027636685,
                                                  "originId": "1700027636685",
                                                  "roleType": 0,
                                                  "aggrConf": {},
                                                  "format": {},
                                                  "isMetric": false,
                                                  "preRelation": "and",
                                                  "filter": {
                                                     "op": "lastSync",
                                                     "val": [
                                                        1
                                                     ],
                                                     "valOption": {
                                                        "anchorOffset": 0,
                                                        "datetimeUnit": "day",
                                                        "hourSharp": true
                                                     },
                                                     "option": {
                                                        "isReportFilter": false,
                                                        "isWhereInAggr": false,
                                                        "dateMode": "relative"
                                                     }
                                                  },
                                                  "name": "日期分区",
                                                  "dataSetId": 1648410,
                                                  "subFilterIds": [],
                                                  "index": 1,
                                                  "showEditComponent": false
                                               }
                                            ],
                                            "measures": [],
                                            "periodCompare": [],
                                            "subMeasures": [],
                                            "annotation": {
                                               "hash": "d751713988987e9331980363e24189ce"
                                            },
                                            "sizes": [],
                                            "topN": {
                                               "orderByList": [
                                                  {
                                                     "manualSortList": [],
                                                     "measure": "1700027636572",
                                                     "dimensions": [],
                                                     "order": "asc",
                                                     "measureUniqueId": 8492020058800387,
                                                     "dimensionsUniqueId": []
                                                  }
                                               ],
                                               "type": "by_result",
                                               "limitUnit": "rows",
                                               "limit": 1,
                                               "dimensions": [],
                                               "orderByListState": [
                                                  {
                                                     "manualSortList": [],
                                                     "measure": "1700027636572",
                                                     "dimensions": [],
                                                     "order": "asc",
                                                     "measureUniqueId": 8492020058800387,
                                                     "dimensionsUniqueId": []
                                                  }
                                               ]
                                            },
                                            "enableNullJoin": false,
                                            "drill": [],
                                            "referenceLine": [],
                                            "display": {
                                               "type": "table",
                                               "conf": {
                                                  "bodyFontUnderline": false,
                                                  "fixedIndex": -1,
                                                  "headerFontColor": "#333333",
                                                  "headerColor": "#F7F8FA",
                                                  "bodyFontSize": 12,
                                                  "gridLine": true,
                                                  "headerFontUnderline": false,
                                                  "gridLineFrameWidth": 1,
                                                  "headerFontSize": 12,
                                                  "alternateRowColor": "#FBFBFC",
                                                  "headerBackground": true,
                                                  "gridLineVertical": true,
                                                  "colSpaceMode": "loose",
                                                  "gridLineFrameStyle": "solid",
                                                  "headerVertical": true,
                                                  "alignDimensionRow": "auto",
                                                  "autoWrap": true,
                                                  "alignDimensionColumn": "auto",
                                                  "gridLineVerticalWidth": 1,
                                                  "version": 33,
                                                  "tableStyle": "classic",
                                                  "gridLineVerticalStyle": "solid",
                                                  "gridLineHorizontal": true,
                                                  "headerFontItalic": false,
                                                  "headerHorizontal": true,
                                                  "gridLineFrame": true,
                                                  "bodyFontItalic": false,
                                                  "rowSpaceMode": "loose",
                                                  "bodyFontColor": "#666666",
                                                  "customColWidth": null,
                                                  "rowHeaderWidth": null,
                                                  "gridLineColor": "#E1E4E8",
                                                  "gridLineHorizontalStyle": "solid",
                                                  "headerFontBold": true,
                                                  "columnNum": 2,
                                                  "alternateRow": true,
                                                  "gridLineHorizontalWidth": 1,
                                                  "alignMeasure": "right",
                                                  "specialValue": {
                                                     "measures": "zero",
                                                     "renderInvalid": "zero",
                                                     "dimensions": "dash"
                                                  },
                                                  "alignDimension": "left",
                                                  "bodyFontBold": false,
                                                  "display": "standard",
                                                  "render": "dom",
                                                  "compactDirection": "horizontal"
                                               },
                                               "enableAdvisor": true,
                                               "queryType": "table"
                                            },
                                            "tableCalculation": {
                                               "rules": []
                                            },
                                            "realMetricTableRouteConfig": {
                                               "isRealMetricQuery": false
                                            }
                                         },
                                         "display": {
                                            "type": "table",
                                            "conf": {
                                               "bodyFontUnderline": false,
                                               "fixedIndex": -1,
                                               "headerFontColor": "#333333",
                                               "headerColor": "#F7F8FA",
                                               "bodyFontSize": 12,
                                               "gridLine": true,
                                               "headerFontUnderline": false,
                                               "gridLineFrameWidth": 1,
                                               "headerFontSize": 12,
                                               "alternateRowColor": "#FBFBFC",
                                               "headerBackground": true,
                                               "gridLineVertical": true,
                                               "colSpaceMode": "loose",
                                               "gridLineFrameStyle": "solid",
                                               "headerVertical": true,
                                               "alignDimensionRow": "auto",
                                               "autoWrap": true,
                                               "alignDimensionColumn": "auto",
                                               "gridLineVerticalWidth": 1,
                                               "version": 33,
                                               "tableStyle": "classic",
                                               "gridLineVerticalStyle": "solid",
                                               "gridLineHorizontal": true,
                                               "headerFontItalic": false,
                                               "headerHorizontal": true,
                                               "gridLineFrame": true,
                                               "bodyFontItalic": false,
                                               "rowSpaceMode": "loose",
                                               "bodyFontColor": "#666666",
                                               "customColWidth": null,
                                               "rowHeaderWidth": null,
                                               "gridLineColor": "#E1E4E8",
                                               "gridLineHorizontalStyle": "solid",
                                               "headerFontBold": true,
                                               "columnNum": 2,
                                               "alternateRow": true,
                                               "gridLineHorizontalWidth": 1,
                                               "alignMeasure": "right",
                                               "specialValue": {
                                                  "measures": "zero",
                                                  "renderInvalid": "zero",
                                                  "dimensions": "dash"
                                               },
                                               "alignDimension": "left",
                                               "bodyFontBold": false,
                                               "display": "standard",
                                               "render": "dom",
                                               "compactDirection": "horizontal"
                                            },
                                            "enableAdvisor": true,
                                            "queryType": "table",
                                            "fieldsFormat": {
                                               "1700027636572": {
                                                  "displayName": "客户",
                                                  "contentType": "link"
                                               },
                                               "1700027636570": {
                                                  "displayName": "集团",
                                                  "contentType": "link"
                                               },
                                               "1700027636709": {
                                                  "displayName": "是否品牌客户",
                                                  "contentType": "link"
                                               },
                                               "1700031768122": {
                                                  "contentType": "link"
                                               }
                                            }
                                         },
                                         "requestId": "aeolus.dashboard.xiang.feng.app_1002347.dashboard_16683.sheet_23103.report_121821.dataset_1648410.componentId_121821.queryScene_dashboard.178971cc-7934-4ddb-bf69-12d0c8ac613b",
                                         "dashboardId": 16683,
                                         "switchConf": {
                                            "dashboardId": 16683,
                                            "waitForDataReady": 0
                                         }
                                      }
    """.formatted(name);
    }


    public String checkIsQianchuan(String advertiserName) {
        try {
            // 名称转半角
            String name = toHalfWidth(advertiserName);

            // 构建 payload
            String payload = buildBrandPayload(name);

            // 请求
            HttpClient client = HttpClient.newHttpClient();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://aeolus.bytedance.com/aeolus/vqs/openApi/v2/vizQuery/query"))
                    .header("App-Id", "1002347")
                    .header("External-Header", "b6aeefe49bf82fe119df8c6220c389e6,187748,0")
                    .header("Open-Api-Token", "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJhcHBfaWQiOiI5RHJEcCtXb2xvcEFucVBoQkw2UVpEU2FtUVJKWHE4YzVhVHpGaFp6YnMxbkpSc1F0aTVmZ0RlWDNiUmhMK00yIiwiZW1haWxfcHJlZml4IjoieGlhbmcuZmVuZyIsImV4cGlyZV90aW1lIjoiMjAyNS0xMi0yMyAwNToyMjozNyIsInR5cGUiOiJ1c2VyIn0.mR8YV9IP351nvdD9f-obDS-hZLwfqax_YesPYaz_K-A")
                    .header("Request-Id", "3a7284ff-b4be-425f-8f6e-fcba1404446c.9w4NHrBsy0DrIrxqiA5SSP.bi.54")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();

            HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString());

            String body = response.body();
            com.alibaba.fastjson2.JSONObject root = com.alibaba.fastjson2.JSONObject.parseObject(body);

            String code = root.getString("code");
            if (!"aeolus/ok".equals(code)) {
                return "0";
            }

            com.alibaba.fastjson2.JSONObject data = root.getJSONObject("data");
            if (data == null) {
                return "0";
            }

            Integer atLeast = data.getInteger("atLeast");
            if (atLeast == null) {
                return "0";
            }

            return atLeast >= 1 ? "1" : "0";

        } catch (Exception e) {
            log.error("checkIsQianchuan error, advertiserName={}, msg={}", advertiserName, e.getMessage());
            return "0"; // 默认非品牌客户
        }
    }


    /**
     * 全局自动刷新所属公司标签 (兜底清洗)
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void autoRefreshCompanyBelong() {
        // 1. 给所有带有 advertiser_name 但没有 company_belong 的数据打上 "好玩"
        String sql1 = "UPDATE metadata_info SET attributes = JSON_SET(attributes, '$.company_belong', '好玩') " +
                "WHERE JSON_EXTRACT(attributes, '$.advertiser_name') IS NOT NULL " +
                "AND JSON_EXTRACT(attributes, '$.company_belong') IS NULL";
        com.mybatisflex.core.row.Db.updateBySql(sql1);

        // 2. 将属于趣为的客户全局更正为 "趣为"
        String sql2 = "UPDATE metadata_info SET attributes = JSON_SET(attributes, '$.company_belong', '趣为') " +
                "WHERE JSON_UNQUOTE(JSON_EXTRACT(attributes, '$.advertiser_name')) IN " +
                "(SELECT DISTINCT advertiser_name FROM qw_wei_policy WHERE advertiser_name IS NOT NULL)";
        com.mybatisflex.core.row.Db.updateBySql(sql2);

        log.info("--- 全局所属公司标签自动清洗完成 ---");
    }

}