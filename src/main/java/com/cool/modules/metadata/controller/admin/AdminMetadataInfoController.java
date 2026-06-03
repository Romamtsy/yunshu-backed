package com.cool.modules.metadata.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.CrudOption;
import com.cool.core.request.R;
import com.cool.modules.metadata.entity.MetadataInfoEntity;
import com.cool.modules.metadata.service.MetadataInfoService;
import com.cool.modules.metamodel.entity.MetamodelAttributeEntity;
import com.mybatisflex.core.query.QueryWrapper;
import io.micrometer.common.util.StringUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.cool.modules.metadata.entity.table.MetadataInfoEntityTableDef.METADATA_INFO_ENTITY;

@Tag(name = "元数据管理-元数据信息", description = "元数据管理-元数据信息")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminMetadataInfoController extends BaseController<MetadataInfoService, MetadataInfoEntity> {

    private MetadataInfoService metadataInfoService;

    public AdminMetadataInfoController(MetadataInfoService metadataInfoService) {
        this.metadataInfoService  = metadataInfoService;
    }

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
        // 初始化逻辑
        setPageOption(createOp()
                .fieldEq(METADATA_INFO_ENTITY.MODEL_ID)
                .keyWordLikeFields(METADATA_INFO_ENTITY.ID));
    }


    @GetMapping("/savePlanAndMaterialAd")
    @Operation(summary = "更新 AD计划/广告 + 素材 元数据", description = "更新 计划/广告 + 素材 元数据")
    @TokenIgnore
    public R savePlanAndMaterialAd() throws Exception {
        metadataInfoService.savePlanAndMaterialAd();
        return R.ok();
    }

    @GetMapping("/savePlanAndMaterialQianchuan")
    @Operation(summary = "更新 千川计划/广告 + 素材 元数据", description = "更新 计划/广告 + 素材 元数据")
    @TokenIgnore
    public R savePlanAndMaterialQianchuan() throws Exception {
        metadataInfoService.savePlanAndMaterialQianchuan();
        return R.ok();
    }

    @GetMapping("/savePlanAndMaterialLocal")
    @Operation(summary = "更新 本地推计划/广告 + 素材 元数据", description = "更新 计划/广告 + 素材 元数据")
    @TokenIgnore
    public R savePlanAndMaterialLocal() throws Exception {
        metadataInfoService.savePlanAndMaterialLocal();
        return R.ok();
    }

    @GetMapping("/savePlanAndMaterialAgent")
    @Operation(summary = "更新 代理商素材库计划/广告 + 素材 元数据", description = "更新 计划/广告 + 素材 元数据")
    @TokenIgnore
    public R savePlanAndMaterialAgent() throws Exception {
        metadataInfoService.savePlanAndMaterialAgent();
        return R.ok();
    }

    @GetMapping("/syncRickData")
    @Operation(summary = "临时 同步风控数据", description = "更新 计划/广告 + 素材 元数据")
    @TokenIgnore
    public R sycnRickData() throws Exception {
        metadataInfoService.syncRickData();
        return R.ok();
    }

    @GetMapping("/saveAccount")
    @Operation(summary = "更新账户元数据", description = "更新账户元数据")
    @TokenIgnore
    public R saveAccount() throws Exception {
        return metadataInfoService.saveAccount();
    }

    @PostMapping("/saveAdvertiser")
    @Operation(summary = "更新广告主元数据", description = "更新广告主元数据")
    @TokenIgnore
    public R saveAdvertiser() throws Exception {
        return metadataInfoService.saveAdvertiser();
    }


    @PostMapping("/updateTichu")
    @Operation(summary = "更新剔除表数据", description = "更新剔除表数据")
    @TokenIgnore
    public void updateTichu() throws Exception {
        service.updateTichu();
    }

    @PostMapping("/updateCost")
    @Operation(summary = "更新历史消耗表", description = "更新历史消耗表")
    @TokenIgnore
    public void updateCost() throws Exception {
        service.updateCost();
    }

    @GetMapping("/checkQianchuan")
    @Operation(summary = "测试千川品牌库查询接口", description = "输入客户名称检查是否为品牌客户")
    @TokenIgnore
    public R checkQianchuan(@RequestParam("advertiserName") String advertiserName) {

        System.out.println(">>> checkQianchuan called, advertiserName=" + advertiserName);

        String result = metadataInfoService.checkIsQianchuan(advertiserName);

        // 关键改动：把结果放到一个对象中，作为 data 返回
        JSONObject data = new JSONObject();
        data.put("is_qianchuan", result);

        return R.ok(data);
    }


    @PostMapping("/autoRefreshCompanyBelong")
    @Operation(summary = "自动清洗所属公司标签", description = "兜底清洗所属公司标签")
    @TokenIgnore
    public R autoRefreshCompanyBelong() {
        metadataInfoService.autoRefreshCompanyBelong();
        return R.ok();
    }


}