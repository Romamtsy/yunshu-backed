package com.cool.modules.metamodel.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.metamodel.entity.MetamodelInfoEntity;
import com.cool.modules.metamodel.service.MetamodelInfoService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;

import static com.cool.modules.metamodel.entity.table.MetamodelInfoEntityTableDef.METAMODEL_INFO_ENTITY;
import static com.cool.modules.user.entity.table.UserInfoEntityTableDef.USER_INFO_ENTITY;

/**
 * 元模型管理-元模型信息
 */
@Tag(name = "元模型管理-元模型信息", description = "元模型管理-元模型信息")
@CoolRestController(api = {"add", "delete", "update", "page", "list", "info"})
public class AdminMetamodelInfoController extends BaseController<MetamodelInfoService, MetamodelInfoEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
        setPageOption(createOp()
                .keyWordLikeFields(METAMODEL_INFO_ENTITY.MODEL_CODE, METAMODEL_INFO_ENTITY.MODEL_NAME));
    }
}