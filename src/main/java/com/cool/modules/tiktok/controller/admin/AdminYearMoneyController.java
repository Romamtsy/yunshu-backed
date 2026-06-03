package com.cool.modules.tiktok.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.tiktok.entity.YearMoneyEntity;
import com.cool.modules.tiktok.service.YearMoneyService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 抖音-上半年红包
 */
@Tag(name = "抖音-上半年红包", description = "抖音-上半年红包")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminYearMoneyController extends BaseController<YearMoneyService, YearMoneyEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

    }
}