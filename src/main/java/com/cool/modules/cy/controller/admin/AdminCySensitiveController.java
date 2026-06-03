package com.cool.modules.cy.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.cy.entity.CySensitiveEntity;
import com.cool.modules.cy.service.CySensitiveService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;

import static com.cool.modules.cy.entity.table.CyBaseEntityTableDef.CY_BASE_ENTITY;
import static com.cool.modules.cy.entity.table.CySensitiveEntityTableDef.CY_SENSITIVE_ENTITY;

/**
 * 策源管理-文案基础
 */
@Tag(name = "策源管理-敏感词汇", description = "策源管理-敏感词汇")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminCySensitiveController extends BaseController<CySensitiveService, CySensitiveEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
    }
}