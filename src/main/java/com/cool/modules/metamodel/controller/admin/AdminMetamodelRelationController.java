package com.cool.modules.metamodel.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.metamodel.entity.MetamodelRelationEntity;
import com.cool.modules.metamodel.service.MetamodelRelationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;

import static com.cool.modules.metamodel.entity.table.MetamodelRelationEntityTableDef.METAMODEL_RELATION_ENTITY;

/**
 * 元模型管理-元模型关系
 */
@Tag(name = "元模型管理-元模型关系", description = "元模型管理-元模型关系")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminMetamodelRelationController extends BaseController<MetamodelRelationService, MetamodelRelationEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
        setPageOption(createOp()
                .fieldEq(METAMODEL_RELATION_ENTITY.PARENT_MODEL, METAMODEL_RELATION_ENTITY.CHILD_MODEL));
    }
}