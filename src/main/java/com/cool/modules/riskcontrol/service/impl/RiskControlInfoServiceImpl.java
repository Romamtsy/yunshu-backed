package com.cool.modules.riskcontrol.service.impl;

import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.publics.feishu.FeiShuEnum;
import com.cool.core.publics.oceanEngine.AccountStatusEnum;
import com.cool.core.publics.oceanEngine.OceanADEnum;
import com.cool.core.publics.oceanEngine.OceanQianChuanEnum;
import com.cool.core.publics.oceanEngine.ReviewResultEnum;
import com.cool.modules.account.vo.AccountMonitorMonthUnqualifiedVo;
import com.cool.modules.account.vo.AccountMonitorMonthVo;
import com.cool.modules.general.entity.TokenEntity;
import com.cool.modules.general.service.TokenService;
import com.cool.modules.metadata.entity.MetadataInfoEntity;
import com.cool.modules.metadata.mapper.MetadataInfoMapper;
import com.cool.modules.metadata.service.MetadataInfoService;
import com.cool.modules.metamodel.entity.MetamodelInfoEntity;
import com.cool.modules.metamodel.service.MetamodelAttributeService;
import com.cool.modules.metamodel.service.MetamodelInfoService;
import com.cool.modules.riskcontrol.entity.RiskControlInfoEntity;
import com.cool.modules.riskcontrol.entity.RiskControlLogEntity;
import com.cool.modules.riskcontrol.entity.RiskScoreInfoEntity;
import com.cool.modules.riskcontrol.mapper.RiskControlInfoMapper;
import com.cool.modules.riskcontrol.service.RiskControlInfoService;
import com.cool.modules.riskcontrol.service.RiskControlLogService;
import com.cool.modules.riskcontrol.service.RiskScoreInfoService;
import com.cool.modules.riskcontrol.vo.RiskControlVo;
import com.cool.modules.riskcontrol.vo.RiskScoreVo;
import com.google.gson.JsonParser;
import com.lark.oapi.Client;
import com.lark.oapi.core.utils.Jsons;
import com.lark.oapi.service.im.v1.model.CreateMessageReq;
import com.lark.oapi.service.im.v1.model.CreateMessageReqBody;
import com.lark.oapi.service.im.v1.model.CreateMessageResp;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.web.client.RestTemplate;

import static com.cool.modules.account.entity.table.AccountMonitorEntityTableDef.ACCOUNT_MONITOR_ENTITY;
import static com.cool.modules.metadata.entity.table.MetadataInfoEntityTableDef.METADATA_INFO_ENTITY;
import static com.cool.modules.riskcontrol.entity.table.RiskControlInfoEntityTableDef.RISK_CONTROL_INFO_ENTITY;
import static com.cool.modules.riskcontrol.entity.table.RiskControlLogEntityTableDef.RISK_CONTROL_LOG_ENTITY;
import static com.mybatisflex.core.query.QueryMethods.*;
import static com.mybatisflex.core.query.QueryMethods.column;
import static com.mybatisflex.core.row.Db.updateBatchById;


import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 风控管理-内容管理
 */
@Slf4j
@Service
public class RiskControlInfoServiceImpl extends BaseServiceImpl<RiskControlInfoMapper, RiskControlInfoEntity> implements RiskControlInfoService {

    private TokenService tokenService;
    private RiskControlLogService riskControlLogService;
    private MetadataInfoMapper metadataInfoMapper;
    private MetamodelInfoService metamodelInfoService;
    private RiskScoreInfoService riskScoreInfoService;
    OkHttpClient client = new OkHttpClient().newBuilder().build();
    MediaType mediaType = MediaType.parse("application/json");
    private static final long RATE_LIMIT_SLEEP_MS = 300;

    public RiskControlInfoServiceImpl( TokenService tokenService, RiskControlLogService riskControlLogService,
                                       MetadataInfoMapper metadataInfoMapper,MetamodelInfoService metamodelInfoService,RiskScoreInfoService riskScoreInfoService) {
        this.tokenService  = tokenService;
        this.riskControlLogService  = riskControlLogService;
        this.metadataInfoMapper  = metadataInfoMapper;
        this.metamodelInfoService  = metamodelInfoService;
        this.riskScoreInfoService  = riskScoreInfoService;
    }

    private static final Map<String, String> BUSINESS_TYPE_MAPPING = Map.of(
            "AGENT", "QIAN_CHUAN",
            "QIANCHUAN", "QIAN_CHUAN",
            "LOCAL", "LOCAL_LIFE",
            "AD", "AD"
    );

    private static final Map<String, String> SCORE_TYPE_MAPPING = Map.of(
            "QIANCHUAN", "QIANCHUAN",
            "LOCAL", "LOCALAD",
            "AD", "AD"
    );

    /**
     * 广告素材预审
     * @return T/F
     */
    @Async
    public void openMaterialAudit() throws Exception{
        // 2026-06-03 暂停送审，素材获取正常
        log.info("送审功能已暂停，跳过本次执行");
        if (true) return;
        // 单次送审5000条
        try {
            // 1. 获取未审核/审核未通过的素材(新数据)
            QueryWrapper qw = select(
                    RISK_CONTROL_INFO_ENTITY.VIDEO_ID,
                    RISK_CONTROL_INFO_ENTITY.ACCOUNT_ID,
                    RISK_CONTROL_INFO_ENTITY.ACCOUNT_TYPE
            ).from(RISK_CONTROL_INFO_ENTITY).where(RISK_CONTROL_INFO_ENTITY.REVIEW_RESULT.in(
                    ReviewResultEnum.UNREVIEWED.getCode(),
                    ReviewResultEnum.REJECT.getCode()
            )).and(RISK_CONTROL_INFO_ENTITY.HISTORICAL_DATA.eq(1)).groupBy(RISK_CONTROL_INFO_ENTITY.VIDEO_ID, RISK_CONTROL_INFO_ENTITY.ACCOUNT_ID,RISK_CONTROL_INFO_ENTITY.ACCOUNT_TYPE);
            List<RiskControlInfoEntity> riskList = mapper.selectListByQueryAs(qw,RiskControlInfoEntity.class);

            if (CollectionUtils.isEmpty(riskList))  {
                log.info("没有待审核的素材");
                return;
            }

            // 2. 获取千川API凭证
            String qianchuanToken = tokenService.list().stream().filter(token -> "qianchuan".equals(token.getTokenType())).toList().get(0).getAccessToken();
            String adToken = tokenService.list().stream().filter(token -> "ad".equals(token.getTokenType())).toList().get(0).getAccessToken();

            // 3. 批量送审
            for (RiskControlInfoEntity risk : riskList) {
                try {
                    List<RiskControlInfoEntity> updateList = new ArrayList<>();
                    // 3.1 构建请求参数
                    Long accountId = risk.getAccountId();
                    String businessType = BUSINESS_TYPE_MAPPING.getOrDefault(
                            risk.getAccountType().toUpperCase(),
                            "AD" // 默认值
                    );
                    String token = "";
                    if (risk.getAccountType().equals("AD") || risk.getAccountType().equals("LOCAL")) {
                        token = adToken;
                    }else{
                        token = qianchuanToken;
                    }

                    JSONObject requestBody = new JSONObject()
                            .put("account_id", accountId)
                            .put("business_type", businessType)
                            .put("type", "VIDEO")
                            .put("data", risk.getVideoId())
                            .put("msg_type", "SEND");

                    // 3.2 发送审核请求
                    OkHttpClient client = new OkHttpClient().newBuilder().build();
                    MediaType mediaType = MediaType.parse("application/json");
                    RequestBody body = RequestBody.create(
                            mediaType,
                            requestBody.toString()
                    );

                    Request request = new Request.Builder()
                            .url(OceanQianChuanEnum.API_END_POINT +
                                    OceanQianChuanEnum.API_SUBMIT_PATH)
                            .method("POST", body)
                            .addHeader("Content-Type", "application/json")
                            .addHeader("Access-Token", token)
                            .build();

                    Response response = client.newCall(request).execute();

                    // 3.3 处理响应
                    if (response.isSuccessful())  {
                        JSONObject result = new JSONObject(response.body().string());
                        if (result.getInt("code")  == 0) {
                            // 获取需要更新的列表
                            List<RiskControlInfoEntity> updateRiskList = list(
                                    new QueryWrapper().where(RISK_CONTROL_INFO_ENTITY.ACCOUNT_ID.eq(accountId)).and(RISK_CONTROL_INFO_ENTITY.VIDEO_ID.eq(risk.getVideoId()))
                            );
                            if (updateRiskList.size() > 0) {
                                for (RiskControlInfoEntity upRisk : updateRiskList) {
                                    // 4. 更新审核ID和状态
                                    upRisk.setReviewId(result.getJSONObject("data").getStr("object_id"));
                                    upRisk.setReviewResult(ReviewResultEnum.AUDITING.getCode());
                                    updateList.add(upRisk);
                                }
                                // 5. 批量更新数据库
                                if (!updateList.isEmpty())  {
                                    updateBatch(updateList);
                                    log.info(" 成功提交{}个素材审核", updateList.size());
                                }
                            }
                        } else {
                            log.error(" 千川审核提交失败：{}", result);
                        }
                    } else {
                        log.error("HTTP 请求失败：{}", response.code());
                    }
                } catch (Exception e) {
                    log.error(" 素材ID[{}]送审异常：", risk.getVideoId(),  e);
                }
            }

        } catch (Exception e) {
            log.error(" 批量送审流程异常：", e);
            throw new RuntimeException("素材审核提交失败");
        }

    };

    @Async
    public void auditResults() throws Exception {
        try {
            List<RiskControlInfoEntity> riskList = list(QueryWrapper.create()
                    .eq(RiskControlInfoEntity::getReviewResult, ReviewResultEnum.AUDITING.getCode()));

            String qianchuanToken = tokenService.list().stream()
                    .filter(token -> "qianchuan".equals(token.getTokenType()))
                    .findFirst().get().getAccessToken();
            String adToken = tokenService.list().stream()
                    .filter(token -> "ad".equals(token.getTokenType()))
                    .findFirst().get().getAccessToken();

            for (int i = 0; i < riskList.size();  i++) {
                RiskControlInfoEntity risk = riskList.get(i);
                String BODY = String.format("?account_id=%d&object_id=%s",  risk.getAccountId(),  risk.getReviewId());
                String token = risk.getAccountType().equals("AD")  || risk.getAccountType().equals("LOCAL")
                        ? adToken : qianchuanToken;

                Request request = new Request.Builder()
                        .url(OceanQianChuanEnum.API_END_POINT + OceanQianChuanEnum.API_RESULT_PATH + BODY)
                        .method("GET", null)
                        .addHeader("Access-Token", token)
                        .build();

                Response response = client.newCall(request).execute();
                JSONObject result = new JSONObject(response.body().string());

                if (result.getInt("code")  == 0) {
                    JSONObject data = result.getJSONObject("data");
                    // 过滤Emoji后设置建议
                    risk.setReviewResult(data.getStr("status"));
                    risk.setReviewAdvise(removeEmoji(data.getStr("reason_text")));   // 关键修改
                    update(risk);

                    RiskControlLogEntity logEntity = new RiskControlLogEntity();
                    logEntity.setMaterialId(risk.getMaterialId());
                    logEntity.setVideoId(risk.getVideoId());
                    logEntity.setAccountId(risk.getAccountId());
                    logEntity.setType(data.getStr("status"));
                    logEntity.setAdvice(removeEmoji(data.getStr("reason_text")));   // 日志也过滤
                    logEntity.setInfoId(risk.getId());
                    logEntity.setPlanId(risk.getPlanId());
                    riskControlLogService.save(logEntity);

                    log.info(" 完成数量 {}/{} ,获取预审结果成功：{}", i, riskList.size(),  result);
                } else {
                    log.error(" 获取预审结果失败：{}", result);
                    if (result.getInt("code")  == 40002){
                        if (risk.getForeignKey() != null){
                            MetadataInfoEntity meta = metadataInfoMapper.selectOneById(risk.getForeignKey());
                            if (meta != null){
                                metadataInfoMapper.deleteById(meta.getId());
                            }
                        }
                        riskControlLogService.delete(risk.getId());
                    }
                }
            }
        } catch (Exception e) {
            log.error(" 获取预审结果异常：", e);
            throw new RuntimeException("获取预审结果失败");
        }
    }

    // Emoji过滤工具方法
    private String removeEmoji(String input) {
        if (input == null) return null;
        // 匹配所有Emoji（包括复合Emoji如  👨‍👩‍👧‍👦）
        return input.replaceAll("[\\p{So}\\p{Cn}]",  "");
    }


    /**
     * 获取违规积分
     * @return
     */
//    @Async
    @Transactional
    public void getScoreTotal() throws Exception{
        // 1.获取全部可用账户
        List<MetamodelInfoEntity> modelList = metamodelInfoService.list();
        Long accountModelId = modelList.stream().filter(model -> model.getModelCode().equals("account")).toList().get(0).getId();

        QueryWrapper qw = new QueryWrapper();
        qw.select(METADATA_INFO_ENTITY.ALL_COLUMNS).from(METADATA_INFO_ENTITY).as("meta")
                .where(METADATA_INFO_ENTITY.MODEL_ID.eq(accountModelId))
                .and(column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.agent_id'))").ne(""))
                .and(column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.account_status'))").eq(AccountStatusEnum.STATUS_ENABLE.getCode()));

        List<MetadataInfoEntity> metaList = metadataInfoMapper.selectListByQuery(qw);
        // 2.获取token列表
        List<TokenEntity> tokenList = tokenService.list();
        String adToken = tokenList.stream().filter(token-> token.getTokenType().equals("ad")).toList().get(0).getAccessToken();
        String qianchuanToken = tokenList.stream().filter(token-> token.getTokenType().equals("qianchuan")).toList().get(0).getAccessToken();

        // 3.API
        String API_END_POINT = OceanADEnum.API_END_POINT;
        String API_SCORE_TOTAL_PATH = OceanADEnum.API_SCORE_TOTAL_PATH;

        List<RiskScoreInfoEntity> riskScoreInfoList = new ArrayList<>();
        // 4.批量获取积分数据
        for (int i = 0; i < metaList.size(); i++) {
            MetadataInfoEntity meta = metaList.get(i);
            Long accountId = meta.getId();
            String scoreType = SCORE_TYPE_MAPPING.getOrDefault(
                    meta.getDataType().toUpperCase(),
                    "AD" // 默认值
            );
            String token = "";
            if (meta.getDataType().equals("AD") || meta.getDataType().equals("LOCAL")) {
                token = adToken;
            }else{
                token = qianchuanToken;
            }

            String BODY = "?advertiser_id=" + accountId +
                    "&business_line=" + scoreType +
                    "&filtering=%7B%22year%22%3A%222025%22%7D";
            Request request = new Request.Builder()
                    .url(API_END_POINT + API_SCORE_TOTAL_PATH + BODY)
                    .method("GET", null)
                    .addHeader("Access-Token", token)
                    .build();
            JSONObject result = new JSONObject();
            do {
            Response response = client.newCall(request).execute();
            result = new JSONObject(response.body().string());
                if (result.getInt("code") == 0) {
                    JSONObject data = result.getJSONObject("data");
                    if (data == null){
                        log.warn("账户:"+ accountId +"数据异常,result.data=null");
                        continue;
                    }
                    List<JSONObject> scoreInfoList = data.getBeanList("score_info_list", JSONObject.class);
                    if(scoreInfoList.size() > 0){
                        JSONObject scoreInfo = scoreInfoList.get(0);
                        RiskScoreInfoEntity riskScoreInfo = new RiskScoreInfoEntity();
                        riskScoreInfo.setId(accountId);
                        riskScoreInfo.setDataType(meta.getDataType());
                        riskScoreInfo.setAccountName(meta.getAttributes().getString("account_name"));
                        riskScoreInfo.setAdvertiserName(meta.getAttributes().getString("advertiser_name"));
                        riskScoreInfo.setScore(scoreInfo.getLong("score"));
                        switch (scoreInfo.getStr("illegal_type"))  {
                            case "TWOTHREECLASS":
                                riskScoreInfo.setViolationType("GENERAL");
                                break;
                            case "ONECLASS":
                                riskScoreInfo.setViolationType("SERIOUS");
                                break;
                            case "MINOR":
                                riskScoreInfo.setViolationType("GENERAL");
                                break;
                            case "CRITICAL":
                                riskScoreInfo.setViolationType("SERIOUS");
                                break;
                            default:
                                riskScoreInfo.setViolationType(scoreInfo.getStr("illegal_type"));
                        }
//                        riskScoreInfo.setViolationType(scoreInfo.getStr("illegal_type"));
                        riskScoreInfo.setViolationState(scoreInfo.getLong("score") == 0L ? "有违规无扣罚积分" : "有违规有扣罚积分");
                        riskScoreInfoList.add(riskScoreInfo);
                    }else {
                        log.warn("账户:"+ accountId +"无违规记录");
                    }
                }else {
                    log.warn("账户:"+ accountId +"接口异常" + result);
                    if(result.getInt("code") == 40110){
                        Thread.sleep(RATE_LIMIT_SLEEP_MS);
                    }
                }
            }while (result.getInt("code") != 0);
        }

        // 5.积分数据 增删改

        List<RiskScoreInfoEntity> oldRiskScoreList = riskScoreInfoService.list();
        List<RiskScoreVo> noticeList = new ArrayList<>();
        List<RiskScoreInfoEntity> addList = new ArrayList<>();
        List<RiskScoreInfoEntity> updateList = new ArrayList<>();

        // 创建旧数据的Map以便快速查找
        Map<Long, RiskScoreInfoEntity> oldRiskScoreMap = oldRiskScoreList.stream()
                .collect(Collectors.toMap(RiskScoreInfoEntity::getId,  Function.identity()));
        // 分类处理新数据
        for (RiskScoreInfoEntity newRiskScore : riskScoreInfoList) {
            Long accountId = newRiskScore.getId();

            if (oldRiskScoreMap.containsKey(accountId))  {
                // 更新逻辑
                RiskScoreInfoEntity oldRiskScore = oldRiskScoreMap.get(accountId);

                // 检查分数或违规类型是否有变化
                if (!Objects.equals(oldRiskScore.getScore(),  newRiskScore.getScore()))  {


                    // 添加到通知列表
                    RiskScoreVo noticeVo = new RiskScoreVo();
                    noticeVo.setAccountName(newRiskScore.getAccountName());
                    noticeVo.setAccountId(oldRiskScore.getId());
                    noticeVo.setAdvertiserName(newRiskScore.getAdvertiserName());
                    noticeVo.setOldScore(oldRiskScore.getScore());
                    noticeVo.setNewScore(newRiskScore.getScore());
                    noticeVo.setDataType(newRiskScore.getDataType());
                    noticeVo.setViolationType(newRiskScore.getViolationType().equals("GENERAL") ? "一般违规" : "严重违规");
                    noticeList.add(noticeVo);


                    // 设置更新字段
                    oldRiskScore.setReviewType(2); // 更新为待审核
                    oldRiskScore.setScore(newRiskScore.getScore());
                    oldRiskScore.setViolationType(newRiskScore.getViolationType());
                    oldRiskScore.setViolationState(newRiskScore.getViolationState());

                    updateList.add(oldRiskScore);

                }
            } else {
                addList.add(newRiskScore);
                // 添加到通知列表
                RiskScoreVo noticeVo = new RiskScoreVo();
                noticeVo.setAccountId(newRiskScore.getId());
                noticeVo.setAccountName(newRiskScore.getAccountName());
                noticeVo.setAdvertiserName(newRiskScore.getAdvertiserName());
                noticeVo.setOldScore(0L);
                noticeVo.setNewScore(newRiskScore.getScore());
                noticeVo.setDataType(newRiskScore.getDataType());
                noticeVo.setViolationType(newRiskScore.getViolationType().equals("GENERAL") ? "一般违规" : "严重违规");
                noticeList.add(noticeVo);
            }
        }

        // 找出需要删除的记录(旧数据中有但新数据中没有的)
        List<Long> newAccountIds = riskScoreInfoList.stream()
                .map(RiskScoreInfoEntity::getId)
                .collect(Collectors.toList());

        List<RiskScoreInfoEntity> deleteList = oldRiskScoreList.stream()
                .filter(old -> !newAccountIds.contains(old.getId()))
                .collect(Collectors.toList());

        // 批量执行数据库操作
        if (!addList.isEmpty())  {
            riskScoreInfoService.saveBatch(addList);
        }

        if (!updateList.isEmpty())  {
            riskScoreInfoService.updateBatch(updateList);
        }

        if (!deleteList.isEmpty())  {
            List<Long> deleteIds = deleteList.stream()
                    .map(RiskScoreInfoEntity::getId)
                    .collect(Collectors.toList());
            riskScoreInfoService.removeByIds(deleteIds);
        }

        // 发送变更通知
        if (!noticeList.isEmpty())  {
            sendRiskScoreChangeNotification(noticeList);
        }

    };


    // 发送风险分数变更通知的方法
    private void sendRiskScoreChangeNotification(List<RiskScoreVo> noticeList) throws Exception {
        // 实现通知逻辑，可以是邮件、消息队列、系统通知等

        // 构建模板变量JSON
        Map<String, Object> templateVariable = new HashMap<>();
        templateVariable.put("score_table",  noticeList);

        Map<String, Object> contentData = new HashMap<>();
        contentData.put("template_id",  "AAqhfbuqgqzTO");
        contentData.put("template_version_name",  "1.0.5");
        contentData.put("template_variable",  templateVariable);

        Map<String, Object> content = new HashMap<>();
        content.put("type",  "template");
        content.put("data",  contentData);

        String contentJson = Jsons.DEFAULT.toJson(content);

        // 构建client
        Client client = FeiShuEnum.CLIENT;

        List<String> receiveIds = List.of(
                "ou_945c184bc85bab0ac67fe86831485a8f",
                "ou_1f5bc61e10f315de1cf96f53ca576281",
                "ou_c9d256739bc3e00a229ee8a59bb1fc3b",
                "ou_7db4bc2276f1b9e73a0eb94a5c2a6532"
        );
        for (String receiveId : receiveIds) {
            // 积分变动通知
            CreateMessageReq req = CreateMessageReq.newBuilder()
                    .receiveIdType("open_id")
                    .createMessageReqBody(CreateMessageReqBody.newBuilder()
                            .receiveId(receiveId)
                            .msgType("interactive")
                            .content(contentJson)
                            .build())
                    .build();

            // 发起请求
            CreateMessageResp resp = client.im().v1().message().create(req);
            // 处理服务端错误
            if (!resp.success()) {
                System.out.println(String.format("code:%s,msg:%s,reqId:%s, resp:%s",
                        resp.getCode(), resp.getMsg(), resp.getRequestId(), Jsons.createGSON(true, false).toJson(JsonParser.parseString(new String(resp.getRawResponse().getBody(), StandardCharsets.UTF_8)))));
                return;
            }
            // 业务数据处理
            System.out.println(Jsons.DEFAULT.toJson(resp.getData()));
        }
    }

    QueryWrapper metadataQuery = select(
            METADATA_INFO_ENTITY.DATA_TYPE.as("dataType"),
            column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.advertiser_name'))").as("advertiserName"),
            column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.account_id'))").as("accountId"),
            column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.account_name'))").as("accountName"),
            column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.plan_id'))").as("planId"),
            column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.plan_name'))").as("planName"),
            column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.plan_create_time'))").as("planCreateTime"),
            column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.marketing_target'))").as("marketingTarget"),
            column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.upload_by'))").as("uploadBy"),
            column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.material_name'))").as("materialName"),
            column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.material_type'))").as("materialType"),
            column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.video_id'))").as("videoId"),
            column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.material_opt_status'))").as("materialOptStatus"),
            column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.create_time'))").as("createTime"),
            column("JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.material_id'))").as("materialId")
    ).from(METADATA_INFO_ENTITY).as("meta").where(METADATA_INFO_ENTITY.MODEL_ID.eq("75958206486000110"));

    QueryWrapper logSubQuery = select(
                    column("info_id"),
                    column("JSON_ARRAYAGG(JSON_OBJECT('createTime',create_time,'type',type,'advice',advice))").as("logDetail")
            ).from(RISK_CONTROL_LOG_ENTITY)
            .groupBy("info_id");

    public Page riskControlAmPage(JSONObject requestParams, Page<RiskControlVo> page) {
        QueryWrapper qw =
                select(
                        RISK_CONTROL_INFO_ENTITY.ID,
                        RISK_CONTROL_INFO_ENTITY.REVIEW_ID,
                        RISK_CONTROL_INFO_ENTITY.REVIEW_RESULT,
                        RISK_CONTROL_INFO_ENTITY.REVIEW_ADVISE,
                        RISK_CONTROL_INFO_ENTITY.ACCOUNT_TYPE,
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.advertiser_name'))").as("advertiserName"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.account_id'))").as("accountId"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.account_name'))").as("accountName"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.plan_id'))").as("planId"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.plan_name'))").as("planName"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.plan_create_time'))").as("planCreateTime"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.marketing_target'))").as("marketingTarget"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.upload_by'))").as("uploadBy"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.material_name'))").as("materialName"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.material_type'))").as("materialType"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.video_id'))").as("videoId"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.material_opt_status'))").as("materialOptStatus"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.create_time'))").as("createTime"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.material_id'))").as("materialId"),
                        RISK_CONTROL_INFO_ENTITY.REVIEW_TYPE.as("reviewType"),
                        RISK_CONTROL_INFO_ENTITY.AM_TYPE.as("amType"),
                        RISK_CONTROL_INFO_ENTITY.HISTORICAL_DATA.as("historyData"),
                        RISK_CONTROL_INFO_ENTITY.REMARK.as("remark"),
                        RISK_CONTROL_INFO_ENTITY.VIOLATION_INFO.as("violationInfo"),
                        RISK_CONTROL_INFO_ENTITY.CUS_BACK_INFO.as("cusBackInfo"),
                        column("risk.file")
                ).from(RISK_CONTROL_INFO_ENTITY).as("risk")
                        .where(RISK_CONTROL_INFO_ENTITY.REVIEW_RESULT.eq(ReviewResultEnum.REJECT.getCode()))
                        .and(RISK_CONTROL_INFO_ENTITY.REVIEW_TYPE.eq(1))
                        .and(RISK_CONTROL_INFO_ENTITY.ACCOUNT_TYPE.ne("AGENT"));
        // 根据requestParams添加查询条件
        if (requestParams != null) {
            if (requestParams.containsKey("videoId"))  {
                qw.and(RISK_CONTROL_INFO_ENTITY.VIDEO_ID.eq(requestParams.getStr("videoId")));
            }
            if (requestParams.containsKey("materialId"))  {
                qw.and(RISK_CONTROL_INFO_ENTITY.MATERIAL_ID.eq(requestParams.getStr("materialId")));
            }
            if (requestParams.containsKey("reviewType"))  {
                qw.and(RISK_CONTROL_INFO_ENTITY.REVIEW_TYPE.eq(requestParams.getStr("reviewType")));
            }
            if (requestParams.containsKey("amType"))  {
                qw.and(RISK_CONTROL_INFO_ENTITY.AM_TYPE.eq(requestParams.getStr("amType")));
            }
            if (requestParams.containsKey("dataType"))  {
                qw.and(RISK_CONTROL_INFO_ENTITY.ACCOUNT_TYPE.eq(requestParams.getStr("dataType")));
            }
            if (requestParams.containsKey("materialType"))  {
                qw.and(column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.material_type'))").eq(requestParams.getStr("materialType")));
            }
            if (requestParams.containsKey("accountId"))  {
                qw.and(RISK_CONTROL_INFO_ENTITY.ACCOUNT_ID.eq(requestParams.getLong("accountId")));
            }
            if (requestParams.containsKey("historyData"))  {
                qw.and(RISK_CONTROL_INFO_ENTITY.HISTORICAL_DATA.eq(requestParams.getInt("historyData")));
            }
            if (requestParams.containsKey("accountName"))  {
                qw.and(column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.account_name'))").likeLeft(requestParams.getStr("accountName")));
            }
            if (requestParams.containsKey("advertiserName"))  {
                qw.and(column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.advertiser_name'))").likeLeft(requestParams.getStr("advertiserName")));
            }
            if (requestParams.containsKey("cusBackInfo"))  {
                qw.and(RISK_CONTROL_INFO_ENTITY.CUS_BACK_INFO.likeLeft(requestParams.getStr("cusBackInfo")));
            }
        }
        Page<RiskControlVo> riskList = mapper.paginateAs(page,  qw, RiskControlVo.class);

        // 执行分页查询并映射到VO
        return riskList;
    }

    public Page riskControlReviewPage(JSONObject requestParams, Page<RiskControlVo> page) {
        QueryWrapper qw =
                select(
                        RISK_CONTROL_INFO_ENTITY.ID,
                        RISK_CONTROL_INFO_ENTITY.REVIEW_ID,
                        RISK_CONTROL_INFO_ENTITY.REVIEW_RESULT,
                        RISK_CONTROL_INFO_ENTITY.REVIEW_ADVISE,
                        RISK_CONTROL_INFO_ENTITY.ACCOUNT_TYPE,
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.advertiser_name'))").as("advertiserName"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.account_id'))").as("accountId"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.account_name'))").as("accountName"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.plan_id'))").as("planId"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.plan_name'))").as("planName"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.plan_create_time'))").as("planCreateTime"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.marketing_target'))").as("marketingTarget"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.upload_by'))").as("uploadBy"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.material_name'))").as("materialName"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.material_type'))").as("materialType"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.video_id'))").as("videoId"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.material_opt_status'))").as("materialOptStatus"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.create_time'))").as("createTime"),
                        column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.material_id'))").as("materialId"),
                        RISK_CONTROL_INFO_ENTITY.REVIEW_TYPE.as("reviewType"),
                        RISK_CONTROL_INFO_ENTITY.AM_TYPE.as("amType"),
                        RISK_CONTROL_INFO_ENTITY.HISTORICAL_DATA.as("historyData"),
                        RISK_CONTROL_INFO_ENTITY.VIOLATION_INFO.as("violationInfo"),
                        RISK_CONTROL_INFO_ENTITY.CUS_BACK_INFO.as("cusBackInfo"),
                        RISK_CONTROL_INFO_ENTITY.REMARK.as("remark"),
                        column("risk.file")
                ).from(RISK_CONTROL_INFO_ENTITY).as("risk")
                        .where(RISK_CONTROL_INFO_ENTITY.REVIEW_RESULT.eq(ReviewResultEnum.REJECT.getCode()))
                        .and(RISK_CONTROL_INFO_ENTITY.ACCOUNT_TYPE.ne("AGENT"));
        // 根据requestParams添加查询条件
        if (requestParams != null) {
            if (requestParams.containsKey("videoId"))  {
                qw.and(RISK_CONTROL_INFO_ENTITY.VIDEO_ID.eq(requestParams.getStr("videoId")));
            }
            if (requestParams.containsKey("materialId"))  {
                qw.and(RISK_CONTROL_INFO_ENTITY.MATERIAL_ID.eq(requestParams.getStr("materialId")));
            }
            if (requestParams.containsKey("reviewType"))  {
                qw.and(RISK_CONTROL_INFO_ENTITY.REVIEW_TYPE.eq(requestParams.getStr("reviewType")));
            }
            if (requestParams.containsKey("amType"))  {
                qw.and(RISK_CONTROL_INFO_ENTITY.AM_TYPE.eq(requestParams.getStr("amType")));
            }
            if (requestParams.containsKey("dataType"))  {
                qw.and(RISK_CONTROL_INFO_ENTITY.ACCOUNT_TYPE.eq(requestParams.getStr("dataType")));
            }
            if (requestParams.containsKey("historyData"))  {
                qw.and(RISK_CONTROL_INFO_ENTITY.HISTORICAL_DATA.eq(requestParams.getInt("historyData")));
            }
            if (requestParams.containsKey("materialType"))  {
                qw.and(column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.material_type'))").eq(requestParams.getStr("materialType")));
            }
            if (requestParams.containsKey("accountId"))  {
                qw.and(RISK_CONTROL_INFO_ENTITY.ACCOUNT_ID.eq(requestParams.getLong("accountId")));
            }
            if (requestParams.containsKey("remark"))  {
                qw.and(RISK_CONTROL_INFO_ENTITY.REMARK.likeLeft(requestParams.getStr("remark")));
            }
            if (requestParams.containsKey("accountName"))  {
                qw.and(column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.account_name'))").likeLeft(requestParams.getStr("accountName")));
            }
            if (requestParams.containsKey("advertiserName"))  {
                qw.and(column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.advertiser_name'))").likeLeft(requestParams.getStr("advertiserName")));
            }
        }
        Page<RiskControlVo> riskList = mapper.paginateAs(page,  qw, RiskControlVo.class);

        // 执行分页查询并映射到VO
        return riskList;
    }

    public Page riskControlCompanyPage(JSONObject requestParams, Page<RiskControlVo> page) {
        QueryWrapper qw = select(
                RISK_CONTROL_INFO_ENTITY.ID,
                RISK_CONTROL_INFO_ENTITY.REVIEW_ID,
                RISK_CONTROL_INFO_ENTITY.REVIEW_RESULT,
                RISK_CONTROL_INFO_ENTITY.REVIEW_ADVISE,
                RISK_CONTROL_INFO_ENTITY.ACCOUNT_TYPE,
                column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.advertiser_name'))").as("advertiserName"),
                column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.account_id'))").as("accountId"),
                column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.account_name'))").as("accountName"),
                column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.plan_id'))").as("planId"),
                column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.plan_name'))").as("planName"),
                column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.plan_create_time'))").as("planCreateTime"),
                column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.marketing_target'))").as("marketingTarget"),
                column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.upload_by'))").as("uploadBy"),
                column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.material_name'))").as("materialName"),
                column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.material_type'))").as("materialType"),
                column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.video_id'))").as("videoId"),
                column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.material_opt_status'))").as("materialOptStatus"),
                column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.create_time'))").as("createTime"),
                column("JSON_UNQUOTE(JSON_EXTRACT(risk.attributes, '$.material_id'))").as("materialId"),
                RISK_CONTROL_INFO_ENTITY.REVIEW_TYPE.as("reviewType"),
                RISK_CONTROL_INFO_ENTITY.AM_TYPE.as("amType"),
                column("risk.file")
        ).from(RISK_CONTROL_INFO_ENTITY).as("risk")
                .where(RISK_CONTROL_INFO_ENTITY.REVIEW_RESULT.ne(ReviewResultEnum.APPROVE.getCode()))
                .and(RISK_CONTROL_INFO_ENTITY.ACCOUNT_TYPE.eq("AGENT"));
        // 根据requestParams添加查询条件
        if (requestParams != null) {
            if (requestParams.containsKey("videoId"))  {
                qw.and(RISK_CONTROL_INFO_ENTITY.VIDEO_ID.likeLeft(requestParams.getStr("videoId")));
            }
            if (requestParams.containsKey("materialId"))  {
                qw.and(RISK_CONTROL_INFO_ENTITY.MATERIAL_ID.likeLeft(requestParams.getStr("materialId")));
            }
        }
        Page<RiskControlVo> riskList = mapper.paginateAs(page,  qw, RiskControlVo.class);
        // 执行分页查询并映射到VO
        return riskList;
    }

    private String safe(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    private String buildKey(Long accountId, Long planId, String videoId) {
        return safe(accountId) + "_" + safe(planId) + "_" + safe(videoId);
    }

    private String buildKey1(Long accountId, Long planId) {
        return safe(accountId) + "_" + safe(planId);
    }


//    @Async
//    public void getMeta() {
//
//        List<RiskControlInfoEntity> riskList = list(
//                new QueryWrapper().create().isNull(RiskControlInfoEntity::getForeignKey)
//        );
//
//        List<JSONObject> metaList = mapper.selectTempMeta();
//
//        Map<String, JSONObject> metaMap = new HashMap<>();
//        for (JSONObject meta : metaList) {
//            String key = buildKey(
//                    meta.getLong("account_id"),
//                    meta.getLong("plan_id"),
//                    meta.getStr("video_id")
//            );
//            metaMap.put(key, meta);
//        }
//
//        final int batchSize = 10000;
//        int total = riskList.size();
//        int batches = (total + batchSize - 1) / batchSize;
//
//        for (int i = 0; i < batches; i++) {
//            int from = i * batchSize;
//            int to = Math.min(from + batchSize, total);
//            List<RiskControlInfoEntity> subList = riskList.subList(from, to);
//
//            log.info("开始处理批次 {}/{}，记录范围 {} - {}",
//                    i + 1, batches, from, to);
//
//
//            for (RiskControlInfoEntity item : subList) {
//                String key = buildKey(
//                        item.getAccountId(),
//                        item.getPlanId(),
//                        item.getVideoId()
//                );
//                JSONObject meta = metaMap.get(key);
//
//                if (meta != null) {
//                    item.setAttributes(com.alibaba.fastjson2.JSONObject.from(meta.getJSONObject("attributes")));
//                    item.setForeignKey(meta.getLong("id"));
//                }
//            }
//
//            updateBatch(subList);
//
//            log.info("批次 {}/{} 处理完成，更新了 {} 条记录",
//                    i + 1, batches, subList.size());
//
//        }
//
//        log.info("全部 {} 条数据处理完成", total);
//    }


    @Async
    public void getMeta() {

        List<RiskControlInfoEntity> riskList = list();

        List<JSONObject> metaList = mapper.selectTempMeta();

        Map<String, JSONObject> metaMap = new HashMap<>();
        for (JSONObject meta : metaList) {
            String key = buildKey(
                    meta.getLong("广告主ID"),
                    meta.getLong("计划/广告ID"),
                    meta.getStr("素材名称")
            );
            metaMap.put(key, meta);
        }

        final int batchSize = 10000;
        int total = riskList.size();
        int batches = (total + batchSize - 1) / batchSize;
        List<RiskControlInfoEntity> upList = new ArrayList<>();

        for (int i = 0; i < batches; i++) {
            int from = i * batchSize;
            int to = Math.min(from + batchSize, total);
            List<RiskControlInfoEntity> subList = riskList.subList(from, to);

            log.info("开始处理批次 {}/{}，记录范围 {} - {}",
                    i + 1, batches, from, to);


            for (RiskControlInfoEntity item : subList) {
                String key = buildKey(
                        item.getAccountId(),
                        item.getPlanId(),
                        item.getAttributes().getString("material_name")
                );
                JSONObject meta = metaMap.get(key);

                if (meta != null) {
                    item.setReviewType(2);
                    item.setAmType(meta.getInt("通知客户情况"));
                    upList.add(item);
                }
            }

//            updateBatch(subList);
//
            log.info("批次 {}/{} 处理完成，更新了 {} 条记录",
                    i + 1, batches, subList.size());

        }
        updateBatch(upList);

        log.info("全部 {} 条数据处理完成", upList.size());
    }

    @Async
    public void getCreateTime() {

        List<RiskControlInfoEntity> riskList = list(
                new QueryWrapper().create().eq(RiskControlInfoEntity::getReviewResult,"REJECT")
        );
        // 先获取素材库下的素材id
        List<RiskControlInfoEntity> libList = riskList.stream()
                .filter(res->res.getAttributes().getString("material_type").equals("MATERIAL_LIBRARY"))
                .collect(Collectors.toList());
        Map<String, String> metaMap = new HashMap<>();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        for (RiskControlInfoEntity meta : libList) {
            String key = buildKey1(
                    meta.getAccountId(),
                    meta.getMaterialId()
            );

            metaMap.put(key, meta.getAttributes().getString("create_time"));
        }

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        List<RiskControlInfoEntity> upList = new ArrayList<>();
        riskList.forEach(risk->{
            String key = buildKey1(
                    risk.getAccountId(),
                    risk.getMaterialId()
            );
            String dateStr = metaMap.get(key);

            // ⭐⭐ 必须先判断 null 和 空字符串 ⭐⭐
            if (dateStr != null && !dateStr.isEmpty()) {
                try {
                    Date date = sdf.parse(dateStr);
                    risk.setMaterialCreateTime(date);
                    upList.add(risk);
                } catch (ParseException e) {
                    throw new RuntimeException(e);
                }
            }





        });
        updateBatch(upList);
        log.info("全部 {} 条数据处理完成", upList.size());

    }




}