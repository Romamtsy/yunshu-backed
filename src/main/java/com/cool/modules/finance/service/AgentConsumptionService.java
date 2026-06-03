package com.cool.modules.finance.service;

import com.cool.core.base.BaseService;
import com.cool.modules.finance.entity.AgentConsumptionEntity;

import java.time.LocalDate;

/**
 * 财务-抖音-代理商广告消耗
 */
public interface AgentConsumptionService extends BaseService<AgentConsumptionEntity> {

    int syncAgentConsumption(LocalDate start, LocalDate end);
}
