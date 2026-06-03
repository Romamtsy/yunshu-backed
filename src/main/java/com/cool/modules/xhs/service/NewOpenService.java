package com.cool.modules.xhs.service;

import com.cool.core.base.BaseService;
import com.cool.modules.xhs.entity.NewOpenEntity;

import java.util.List;

/**
 * 小红书-新开客户名单
 */
public interface NewOpenService extends BaseService<NewOpenEntity> {


    /**
     * Excel 导入
     */
    void importExcel(List<NewOpenEntity> list);




}
