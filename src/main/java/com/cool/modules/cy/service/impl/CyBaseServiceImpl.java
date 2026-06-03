package com.cool.modules.cy.service.impl;

import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.publics.coze.CozeService;
import com.cool.core.publics.oceanEngine.AccountStatusEnum;
import com.cool.core.publics.oceanEngine.MaterialTypeEnum;
import com.cool.core.publics.oceanEngine.OceanADEnum;
import com.cool.core.request.R;
import com.cool.modules.account.service.AccountMonitorService;
import com.cool.modules.cy.entity.CyBaseEntity;
import com.cool.modules.cy.mapper.CyBaseMapper;
import com.cool.modules.cy.service.CyBaseService;
import com.cool.modules.general.entity.TokenEntity;
import com.cool.modules.metadata.entity.MetadataInfoEntity;
import com.cool.modules.metadata.service.MetadataInfoService;
import com.cool.modules.metamodel.entity.MetamodelInfoEntity;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mybatisflex.core.query.QueryWrapper;
import okhttp3.Request;
import okhttp3.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.stream.Collectors;

import static com.cool.modules.cy.entity.table.CyBaseEntityTableDef.CY_BASE_ENTITY;
import static com.cool.modules.metadata.entity.table.MetadataInfoEntityTableDef.METADATA_INFO_ENTITY;
import static com.mybatisflex.core.query.QueryMethods.column;

/**
 * 策源管理-文案基础
 */
@Service
public class CyBaseServiceImpl extends BaseServiceImpl<CyBaseMapper, CyBaseEntity> implements CyBaseService {
    private static final Logger log = LoggerFactory.getLogger(CyBaseServiceImpl.class);
    private CozeService cozeService;

    public CyBaseServiceImpl(CozeService cozeService) {
        this.cozeService  = cozeService;
    }

    /**
     * 文案基础-链接转文案
     * @return
     */
    @Transactional
    public R shareToContent(JSONObject requestParams) throws IOException, InterruptedException, NoSuchAlgorithmException {
        String keyword = requestParams.getStr("keyword");
        String url = requestParams.getStr("url");
        String taskId = "TASK_" + System.currentTimeMillis()  + "_" +
                UUID.randomUUID().toString().substring(0,  6);

        int shareNum = 0;
        List<CyBaseEntity> cyBaseList = new ArrayList<>();
        List<String> videoList = new ArrayList<>();
        do{
            Map<String, Object> parameters = new HashMap<>();
            parameters.put("url", url);
            List<JsonObject> videos = cozeService.cozePutService("7563118850599550995",parameters);
            url = "";
            for (int i = 0; i < videos.size(); i++) {
                JsonObject jsonObject = videos.get(i);
                String shareUrl = jsonObject.get("share_url").getAsString();
                String videoUrl = jsonObject.get("video_url").getAsString();
                if(!videoUrl.isBlank()){
                    CyBaseEntity cyBaseEntity = new CyBaseEntity();
                    cyBaseEntity.setTaskId(taskId);
                    cyBaseEntity.setKeywords(keyword);
                    cyBaseEntity.setShareAds(shareUrl);
                    cyBaseEntity.setVideoAds(videoUrl);
                    cyBaseList.add(cyBaseEntity);
                    videoList.add(videoUrl);
                }else {
                    url += shareUrl + "             ,";
                }
            }
            if (url.equals("")){
                break;
            }
            shareNum++;
        }while (shareNum < 30);
        if (videoList.size() == 0){
            return R.error("无视频链接");
        }

        int videoNum = 0;
        do {
            Map<String, Object> contentParameters = new HashMap<>();
            contentParameters.put("list", videoList);
            List<JsonObject> contents = cozeService.cozePutService("7563198578887639082",contentParameters);
            videoList.clear();
            for (int i = 0; i < contents.size(); i++) {
                JsonObject jsonObject = contents.get(i);
                String videoUrl = jsonObject.get("video_url").getAsString();
                CyBaseEntity cyBaseEntity = cyBaseList.stream().filter(base->base.getVideoAds().equals(videoUrl)).toList().get(0);

                JsonElement contentElement = jsonObject.get("content");
                String content = "";

                // 检查字段是否存在且不是 null
                if (contentElement != null && !contentElement.isJsonNull() && !contentElement.getAsString().equals(""))  {
                    content = contentElement.getAsString();
                    cyBaseEntity.setContent(content);
                }else {
                    videoList.add(cyBaseEntity.getVideoAds());
                }

            }

            if (videoList.size() == 0){
                break;
            }
            videoNum++;
        }while (videoNum < 30);

        cyBaseList = cyBaseList.stream().filter(base->base.getContent() != null).toList();
        if (cyBaseList.size() > 0) {
            saveBatch(cyBaseList);
           return R.ok("关键字:"+keyword+",生成文案:"+cyBaseList.size()+"条");
        }else {
            return R.error("无生成文案");
        }

    };


    /**
     * 文案基础-链接转文案
     * @return
     */
    public List<String> getKeywordGroupList() throws IOException, InterruptedException, NoSuchAlgorithmException {
        QueryWrapper qw = new QueryWrapper();
        qw.select(CY_BASE_ENTITY.KEYWORDS).from(CY_BASE_ENTITY).groupBy(CY_BASE_ENTITY.KEYWORDS);
        return mapper.selectListByQueryAs(qw,String.class);
    };


}