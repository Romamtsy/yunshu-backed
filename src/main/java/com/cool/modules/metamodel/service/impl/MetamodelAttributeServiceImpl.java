package com.cool.modules.metamodel.service.impl;

import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.metamodel.entity.MetamodelAttributeEntity;
import com.cool.modules.metamodel.mapper.MetamodelAttributeMapper;
import com.cool.modules.metamodel.service.MetamodelAttributeService;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.stereotype.Service;

import java.util.List;
import static com.cool.modules.metamodel.entity.table.MetamodelAttributeEntityTableDef.METAMODEL_ATTRIBUTE_ENTITY;

/**
 * 元模型管理-元模型属性
 */
@Service
public class MetamodelAttributeServiceImpl extends BaseServiceImpl<MetamodelAttributeMapper, MetamodelAttributeEntity> implements MetamodelAttributeService {

    @Override
    public List<MetamodelAttributeEntity> listByModelId(Long modelId) {
        QueryWrapper query = QueryWrapper.create()
                .select()
                .from(METAMODEL_ATTRIBUTE_ENTITY)
                .where(METAMODEL_ATTRIBUTE_ENTITY.MODEL_ID.eq(modelId));
        return mapper.selectListByQuery(query);
    }
}