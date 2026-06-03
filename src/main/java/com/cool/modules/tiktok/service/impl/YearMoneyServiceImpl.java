package com.cool.modules.tiktok.service.impl;

import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.tiktok.entity.YearMoneyEntity;
import com.cool.modules.tiktok.mapper.YearMoneyMapper;
import com.cool.modules.tiktok.service.YearMoneyService;
import org.springframework.stereotype.Service;

/**
 * 抖音-上半年红包
 */
@Service
public class YearMoneyServiceImpl extends BaseServiceImpl<YearMoneyMapper, YearMoneyEntity> implements YearMoneyService {
}