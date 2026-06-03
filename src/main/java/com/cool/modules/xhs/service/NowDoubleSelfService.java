package com.cool.modules.xhs.service;

import com.cool.core.base.BaseService;
import com.cool.modules.xhs.entity.NowDoubleSelfEntity;

import java.util.List;

/**
 * 小红书-双月自运营率表
 */
public interface NowDoubleSelfService extends BaseService<NowDoubleSelfEntity> {

    /**
     * 全量同步双月统计（从4张表聚合 → 清表 → 写入）
     */
    void syncAll();

    /**
     * 获取自运营监测汇总表中已有的所属双月列表。
     */
    List<String> belongMonthList();


}
