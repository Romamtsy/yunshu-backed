package com.cool.modules.riskcontrol.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.riskcontrol.entity.RiskControlLogEntity;
import com.cool.modules.riskcontrol.service.RiskControlLogService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;

import static com.cool.modules.account.entity.table.AccountMonitorEntityTableDef.ACCOUNT_MONITOR_ENTITY;
import static com.cool.modules.riskcontrol.entity.table.RiskControlLogEntityTableDef.RISK_CONTROL_LOG_ENTITY;

/**
 * 风控管理-日志管理
 */
@Tag(name = "风控管理-日志管理", description = "风控管理-日志管理")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminRiskControlLogController extends BaseController<RiskControlLogService, RiskControlLogEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
        setListOption(createOp()
                .fieldEq(RISK_CONTROL_LOG_ENTITY.INFO_ID));
    }
}