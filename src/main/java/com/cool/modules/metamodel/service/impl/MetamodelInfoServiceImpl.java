package com.cool.modules.metamodel.service.impl;

import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.metamodel.entity.MetamodelInfoEntity;
import com.cool.modules.metamodel.mapper.MetamodelInfoMapper;
import com.cool.modules.metamodel.service.MetamodelInfoService;
import org.springframework.stereotype.Service;

/**
 * 元模型管理-元模型信息
 */
@Service
public class MetamodelInfoServiceImpl extends BaseServiceImpl<MetamodelInfoMapper, MetamodelInfoEntity> implements MetamodelInfoService {
}