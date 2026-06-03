package com.cool.modules.xhs.service;

import com.cool.core.base.BaseService;
import com.cool.modules.xhs.entity.BimonthlyGoalEntity;

import java.math.BigDecimal;


/**
 * 小红书-双月目标配置
 */
public interface BimonthlyGoalService extends BaseService<BimonthlyGoalEntity> {


    BigDecimal getTargetByPeriod(String bimonthPeriod);

    void saveOrUpdateTarget(String bimonthPeriod, BigDecimal target);


}
