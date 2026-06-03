package com.cool.modules.tiktok.service;

import com.cool.core.base.BaseService;
import com.cool.modules.tiktok.entity.ArkCostEntity;

/**
 * 巨量方舟消耗明细数据
 */
public interface ArkCostService extends BaseService<ArkCostEntity> {

    /**
     * 执行自动化抓取与入库（巨量方舟）
     */
    void syncArkCostData();


}
