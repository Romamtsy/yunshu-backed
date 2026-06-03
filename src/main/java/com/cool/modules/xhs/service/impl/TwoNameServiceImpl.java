package com.cool.modules.xhs.service.impl;

import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.xhs.entity.TwoNameEntity;
import com.cool.modules.xhs.mapper.TwoNameMapper;
import com.cool.modules.xhs.service.TwoNameService;
import org.springframework.stereotype.Service;

/**
 * 小红书-二代名称表
 */
@Service
public class TwoNameServiceImpl extends BaseServiceImpl<TwoNameMapper, TwoNameEntity> implements TwoNameService {
}