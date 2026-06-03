package com.cool.modules.metamodel.service.impl;

import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.metamodel.entity.MetamodelRelationEntity;
import com.cool.modules.metamodel.mapper.MetamodelRelationMapper;
import com.cool.modules.metamodel.service.MetamodelRelationService;
import org.springframework.stereotype.Service;

/**
 * 元模型管理-元模型关系
 */
@Service
public class MetamodelRelationServiceImpl extends BaseServiceImpl<MetamodelRelationMapper, MetamodelRelationEntity> implements MetamodelRelationService {
}