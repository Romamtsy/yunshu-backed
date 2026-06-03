package com.cool.modules.tiktok.service;

import com.cool.core.base.BaseService;
import com.cool.modules.tiktok.entity.ChuanChuanFirstPublishMaterialEntity;

/**
 * 千川首发素材指标表
 */
public interface ChuanChuanFirstPublishMaterialService extends BaseService<ChuanChuanFirstPublishMaterialEntity> {
    void syncData();
    void syncData(String period);
}
