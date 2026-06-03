package com.cool.modules.xhs.service;

import com.cool.core.base.BaseService;
import com.cool.modules.xhs.entity.FlowCustomerEntity;

import java.util.List;

/**
 * 小红书-双月流转客户名单
 */
public interface FlowCustomerService extends BaseService<FlowCustomerEntity> {

    /**
     * Excel 导入
     */
    void importExcel(List<FlowCustomerEntity> list);

}
