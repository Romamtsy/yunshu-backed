package com.cool.modules.tiktok.service;

import com.cool.core.base.BaseService;
import com.cool.modules.tiktok.entity.ChuanChuanHighQualityMaterialEntity;

/**
 * 千川优质素材指标表
 */
public interface ChuanChuanHighQualityMaterialService extends BaseService<ChuanChuanHighQualityMaterialEntity> {
    void syncData();
    void syncData(String period);
}
