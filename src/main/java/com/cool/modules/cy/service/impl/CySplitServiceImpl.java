package com.cool.modules.cy.service.impl;

import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.publics.coze.CozeService;
import com.cool.core.request.R;
import com.cool.modules.cy.entity.CyBaseEntity;
import com.cool.modules.cy.entity.CyMimicEntity;
import com.cool.modules.cy.entity.CySensitiveEntity;
import com.cool.modules.cy.entity.CySplitEntity;
import com.cool.modules.cy.mapper.CySplitMapper;
import com.cool.modules.cy.service.CyBaseService;
import com.cool.modules.cy.service.CyMimicService;
import com.cool.modules.cy.service.CySensitiveService;
import com.cool.modules.cy.service.CySplitService;
import com.cool.modules.metadata.entity.MetadataInfoEntity;
import com.google.gson.JsonObject;
import com.mybatisflex.core.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 策源管理-文案拆解
 */
@Service
public class CySplitServiceImpl extends BaseServiceImpl<CySplitMapper, CySplitEntity> implements CySplitService {
    private static final Logger log = LoggerFactory.getLogger(CyBaseServiceImpl.class);
    private CozeService cozeService;
    private CyBaseService cyBaseService;
    private CySensitiveService cySensitiveService;
    private CyMimicService cyMimicService;

    public CySplitServiceImpl(CozeService cozeService,CyBaseService cyBaseService,
                              CySensitiveService cySensitiveService,CyMimicService cyMimicService) {
        this.cozeService  = cozeService;
        this.cyBaseService  = cyBaseService;
        this.cySensitiveService  = cySensitiveService;
        this.cyMimicService  = cyMimicService;
    }

    /**
     * 文案拆解/组合/润色
     * @return
     */
    @Transactional
    public R splitOrMimic(JSONObject requestParams) throws Exception {
    // 1.获取请求参数
        String keywords = requestParams.getStr("keyword");
        Integer number = requestParams.getInt("number");
        String productName = requestParams.getStr("productName");
        String mainProduct = requestParams.getStr("mainProduct");
        String inferProduct = requestParams.getStr("inferProduct");
        String limit = requestParams.getStr("limit");
        String mechanism = requestParams.getStr("mechanism");
        String people = requestParams.getStr("people");
        String sence = requestParams.getStr("sence");
        String type = requestParams.getStr("type");
        // 通过关键字获取内容
        List<String> contentList = cyBaseService.list(
                new QueryWrapper().create()
                        .eq(CyBaseEntity::getKeywords, keywords)
        ).stream().map(CyBaseEntity::getContent).toList();
        List<String> sensitiveList = cySensitiveService.list().stream().map(CySensitiveEntity::getSensitiveWord).toList();
        String taskId = "TASK_" + System.currentTimeMillis()  + "_" +
                UUID.randomUUID().toString().substring(0,  6);

        // 2.扣子文案拆解
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("sensitive_words", sensitiveList);
        parameters.put("contentlist", contentList);
        List<JsonObject> splitList = cozeService.cozePutService("7563484389793234994",parameters);
        log.info(splitList.toString());
        List<CySplitEntity> cySplitEntityList = new ArrayList<>();
        for (int i = 0; i < splitList.size(); i++) {
           log.info(splitList.get(i).toString());
            JsonObject jsonObject = splitList.get(i);
            String content = contentList.get(i);
            String qsm_list = jsonObject.get("qsm_list").getAsString();
            String cdhs_list = jsonObject.get("cdhs_list").getAsString();
            String zw_list = jsonObject.get("zw_list").getAsString();
            String i_qsm_list = jsonObject.get("i_qsm_list").getAsString();
            String i_zw_list = jsonObject.get("i_zw_list").getAsString();
            String i_cdhs_list = jsonObject.get("i_cdhs_list").getAsString();
            CySplitEntity cySplitEntity = new CySplitEntity();
            // 关键字/任务/内容
            cySplitEntity.setKeywords(keywords);
            cySplitEntity.setTaskId(taskId);
            cySplitEntity.setContent(content);
            // 拆解
            cySplitEntity.setThreeSeconds(qsm_list);
            cySplitEntity.setMainText(zw_list);
            cySplitEntity.setPromotion(cdhs_list);
            // 仿写
            cySplitEntity.setIThreeSeconds(i_qsm_list);
            cySplitEntity.setIMainText(i_zw_list);
            cySplitEntity.setIPromotion(i_cdhs_list);

            cySplitEntityList.add(cySplitEntity);
        }
        remove(new QueryWrapper().create()
                .eq(CySplitEntity::getKeywords, keywords));
        if (cySplitEntityList.size() > 0){
            saveBatch(cySplitEntityList);
        }

        // 文案组合
        List<String> shuffledQsm = cySplitEntityList.stream()
                .map(CySplitEntity::getIThreeSeconds)
                .collect(Collectors.toList());   // 创建可变ArrayList

        List<String> shuffledZw = cySplitEntityList.stream()
                .map(CySplitEntity::getIMainText)
                .collect(Collectors.toList());

        List<String> shuffledCdhs = cySplitEntityList.stream()
                .map(CySplitEntity::getIPromotion)
                .collect(Collectors.toList());
        List<String> combinationList = new ArrayList<>();
        for (int i = 0; i < number; i++) {
            // 当列表用完时重新打乱
            if (i > 0 && i % shuffledQsm.size()  == 0) Collections.shuffle(shuffledQsm);
            if (i > 0 && i % shuffledZw.size()  == 0) Collections.shuffle(shuffledZw);
            if (i > 0 && i % shuffledCdhs.size()  == 0) Collections.shuffle(shuffledCdhs);
            combinationList.add(
                    shuffledQsm.get(i  % shuffledQsm.size())  +
                            shuffledZw.get(i  % shuffledZw.size())  +
                            shuffledCdhs.get(i  % shuffledCdhs.size())
            );
        }
        // combinationList分组进行请求
        int batchSize = 10;
        List<CyMimicEntity> cyMimicEntityList = new ArrayList<>();
        for (int i = 0; i < combinationList.size();  i += batchSize) {
            int end = Math.min(i  + batchSize, combinationList.size());
            List<String> batch = combinationList.subList(i,  end);

            // 处理当前批次
            List<CyMimicEntity> batchEntities = processMimicBatch(
                    batch, keywords, taskId, productName, mainProduct,
                    inferProduct, mechanism, limit , people, sence, type
            );

            cyMimicEntityList.addAll(batchEntities);
        }
        if (cyMimicEntityList.size() > 0){
            cyMimicService.saveBatch(cyMimicEntityList);
            return R.ok( type + "文案:" + cyMimicEntityList.size() + "条");
        }else {
            return R.error("无生成" + type + "文案");

        }

    }

    // 辅助方法：处理润色批次
    private List<CyMimicEntity> processMimicBatch(List<String> batch,
                                                  String keywords,
                                                  String taskId,
                                                  String productName,
                                                  String mainProduct,
                                                  String inferProduct,
                                                  String mechanism,
                                                  String limit,
                                                  String people,
                                                  String sence,
                                                  String type) throws IOException, NoSuchAlgorithmException {
        Map<String, Object> params = new HashMap<>();
        params.put("list",  batch);
        params.put("product_name",  productName);
        params.put("product_detail_main",  mainProduct);
        params.put("product_detail_infer",  inferProduct);
        params.put("product_mechanism",  mechanism);
        params.put("limit",  limit);
        params.put("people",  people);
        params.put("sence",  sence);
        params.put("type",  type);
        List<JsonObject> mimicResults = new ArrayList<>();
        if (type.equals("裂变")){
            mimicResults = cozeService.cozePutService(
                    "7563484454296911881", params);
        }else {
            mimicResults = cozeService.cozePutService(
                    "7566097784527601715", params);
        }


        // 确保结果和原始批次大小一致
        if (mimicResults.size()  != batch.size())  {
            throw new IllegalStateException("润色结果与输入批次大小不匹配");
        }

        List<CyMimicEntity> entities = new ArrayList<>();
        for (int i = 0; i < batch.size();  i++) {
            entities.add(createMimicEntity(
                    mimicResults.get(i),
                    batch.get(i),
                    keywords,
                    taskId,
                    productName,
                    mainProduct,
                    inferProduct,
                    mechanism,
                    limit,
                    people,
                    sence,
                    type
            ));
        }
        return entities;
    }

    // 辅助方法：创建润色实体
    private CyMimicEntity createMimicEntity(JsonObject json,
                                            String oldContent,
                                            String keywords,
                                            String taskId,
                                            String productName,
                                            String mainProduct,
                                            String inferProduct,
                                            String mechanism,
                                            String limit,
                                            String people,
                                            String sence,
                                            String type) {
        CyMimicEntity entity = new CyMimicEntity();

        entity.setOldContent(oldContent);
        entity.setNewContent(json.get("newContent").getAsString());
        entity.setTaskId(taskId);
        entity.setKeywords(keywords);

        entity.setProductName(productName);
        entity.setCreateType(type);
        entity.setProductDetailMain(mainProduct);
        entity.setProductDetailInfer(inferProduct);
        entity.setProductMechanism(mechanism);
        entity.setPeople(people);
        entity.setSence(sence);
        entity.setLimit(limit);

        return entity;
    }

}