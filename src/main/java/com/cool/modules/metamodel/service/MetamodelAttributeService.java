package com.cool.modules.metamodel.service;

import com.cool.core.base.BaseService;
import com.cool.modules.metamodel.entity.MetamodelAttributeEntity;

import java.util.List;

/**
 * 元模型管理-元模型属性
 */
public interface MetamodelAttributeService extends BaseService<MetamodelAttributeEntity> {

    /**
     * 根据模型ID查询属性列表
     * @param modelId 模型ID
     * @return 属性列表
     */
    List<MetamodelAttributeEntity> listByModelId(Long modelId);
}
