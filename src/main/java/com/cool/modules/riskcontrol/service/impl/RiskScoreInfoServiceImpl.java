package com.cool.modules.riskcontrol.service.impl;

import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.riskcontrol.entity.RiskScoreInfoEntity;
import com.cool.modules.riskcontrol.mapper.RiskScoreInfoMapper;
import com.cool.modules.riskcontrol.service.RiskScoreInfoService;
import com.cool.modules.riskcontrol.vo.RiskControlVo;
import com.mybatisflex.core.paginate.Page;
import org.springframework.stereotype.Service;

/**
 * 风控管理-内容管理
 */
@Service
public class RiskScoreInfoServiceImpl extends BaseServiceImpl<RiskScoreInfoMapper, RiskScoreInfoEntity> implements RiskScoreInfoService {
}