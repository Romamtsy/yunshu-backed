package com.cool.modules.xhs.service;

import com.cool.core.base.BaseService;
import com.cool.modules.xhs.entity.BimonthBaseEntity;

/**
 * 小红书-双月基础明细基表 Service
 */
public interface BimonthBaseService extends BaseService<BimonthBaseEntity> {

    /**
     * 全量生成所有双月基础明细数据
     * 扫描 xhs_target_detail 全表，自动按 dateKey 归属到双月，并重建所有周期
     */
    void generateAllBase();
}
