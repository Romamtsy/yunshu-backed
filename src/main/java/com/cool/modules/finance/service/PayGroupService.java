package com.cool.modules.finance.service;

import com.cool.core.base.BaseService;
import com.cool.modules.finance.entity.PayGroupEntity;

import java.util.List;

/**
 * 财务-集团打款方映射
 */
public interface PayGroupService extends BaseService<PayGroupEntity> {

    /**
     * 按平台获取集团名称列表（去重）
     */
    List<String> getGroupListByPlatform(String platform);
}
