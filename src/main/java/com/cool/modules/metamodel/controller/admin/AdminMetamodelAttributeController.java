package com.cool.modules.metamodel.controller.admin;

import cn.hutool.core.lang.Dict;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R;
import com.cool.modules.dict.entity.DictTypeEntity;
import com.cool.modules.metadata.service.MetadataInfoService;
import com.cool.modules.metamodel.entity.MetamodelAttributeEntity;
import com.cool.modules.metamodel.service.MetamodelAttributeService;
import com.mybatisflex.core.query.QueryWrapper;
import io.micrometer.common.util.StringUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;

import java.util.List;

import static com.cool.modules.metamodel.entity.table.MetamodelAttributeEntityTableDef.METAMODEL_ATTRIBUTE_ENTITY;

/**
 * 元模型管理-元模型属性
 */
@Tag(name = "元模型管理-元模型属性", description = "元模型管理-元模型属性")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminMetamodelAttributeController extends BaseController<MetamodelAttributeService, MetamodelAttributeEntity> {
    private MetamodelAttributeService metamodelAttributeService;

    public AdminMetamodelAttributeController(MetamodelAttributeService metamodelAttributeService) {
        this.metamodelAttributeService  = metamodelAttributeService;
    }

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
        setPageOption(createOp()
                .fieldEq(METAMODEL_ATTRIBUTE_ENTITY.MODEL_ID)
                .keyWordLikeFields(METAMODEL_ATTRIBUTE_ENTITY.ATTRIBUTE_NAME, METAMODEL_ATTRIBUTE_ENTITY.ATTRIBUTE_CODE));
        setListOption(
                createOp().fieldEq(METAMODEL_ATTRIBUTE_ENTITY.MODEL_ID)
        );
    }

    /**
     * 新增-重写
     * <p>
     * // * @param t 实体对象
     */
    @Operation(summary = "新增-重写", description = "新增信息，对应后端的实体类")
    @PostMapping("/add")
    protected R add(@RequestAttribute() JSONObject requestParams) {
        String attributeCode = requestParams.getStr("attributeCode");
        String attributeName = requestParams.getStr("attributeName");
        String modelId = requestParams.getStr("modelId");

        // 构建查询条件
        QueryWrapper queryWrapper = new QueryWrapper();

        // 添加三个查询条件
        if (StringUtils.isNotBlank(attributeCode))  {
            queryWrapper.eq("attribute_code",  attributeCode);
        }
        if (StringUtils.isNotBlank(modelId))  {
            queryWrapper.eq("model_id",  modelId);
        }

        // 执行查询
        List<MetamodelAttributeEntity> metamodelAttributeEntity = metamodelAttributeService.list(queryWrapper);

        // 检查是否已存在记录
        if (!metamodelAttributeEntity.isEmpty())  {
            return R.error(" 已存在相同属性配置，请勿重复添加");
        }

        return super.add(requestParams);
    }
}