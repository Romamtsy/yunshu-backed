package com.cool.modules.cy.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R;
import com.cool.modules.cy.entity.CyMimicEntity;
import com.cool.modules.cy.service.CyMimicService;
import com.cool.modules.cy.service.CySplitService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import static com.cool.modules.account.entity.table.AccountMonitorEntityTableDef.ACCOUNT_MONITOR_ENTITY;
import static com.cool.modules.cy.entity.table.CyMimicEntityTableDef.CY_MIMIC_ENTITY;

/**
 * 策源管理-文案基础
 */
@Tag(name = "策源管理-文案润色", description = "策源管理-文案润色")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminCyMimicController extends BaseController<CyMimicService, CyMimicEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
        setPageOption(createOp()
                .fieldEq(CY_MIMIC_ENTITY.KEYWORDS,CY_MIMIC_ENTITY.CREATE_TYPE));
    }


}