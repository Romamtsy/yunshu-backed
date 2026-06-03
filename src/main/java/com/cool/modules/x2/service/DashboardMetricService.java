package com.cool.modules.x2.service;

import com.cool.core.base.BaseService;
import com.cool.modules.x2.entity.DashboardMetricEntity;

import java.util.List;

/**
 * 小红书x2-总表
 */
public interface DashboardMetricService extends BaseService<DashboardMetricEntity> {


    List<DashboardMetricEntity> overview(String doubleMonth);

    void updateOne(DashboardMetricEntity dto);
}
