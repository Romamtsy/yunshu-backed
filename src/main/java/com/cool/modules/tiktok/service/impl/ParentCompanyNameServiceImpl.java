package com.cool.modules.tiktok.service.impl;

import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.tiktok.entity.ParentCompanyNameEntity;
import com.cool.modules.tiktok.mapper.ParentCompanyNameMapper;
import com.cool.modules.tiktok.service.ParentCompanyNameService;
import org.springframework.stereotype.Service;

/**
 * 所属公司表
 */
@Service
public class ParentCompanyNameServiceImpl extends BaseServiceImpl<ParentCompanyNameMapper, ParentCompanyNameEntity> implements ParentCompanyNameService {
}