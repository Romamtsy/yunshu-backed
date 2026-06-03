package com.cool.modules.riskcontrol.service.impl;

import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.riskcontrol.entity.RiskControlLogEntity;
import com.cool.modules.riskcontrol.mapper.RiskControlLogMapper;
import com.cool.modules.riskcontrol.service.RiskControlLogService;
import org.springframework.stereotype.Service;

/**
 * 风控管理-日志管理
 */
@Service
public class RiskControlLogServiceImpl extends BaseServiceImpl<RiskControlLogMapper, RiskControlLogEntity> implements RiskControlLogService {
}