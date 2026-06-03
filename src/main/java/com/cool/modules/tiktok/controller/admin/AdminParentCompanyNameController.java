package com.cool.modules.tiktok.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.tiktok.entity.ParentCompanyNameEntity;
import com.cool.modules.tiktok.service.ParentCompanyNameService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 所属公司表
 */
@Tag(name = "所属公司表", description = "所属公司表")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminParentCompanyNameController extends BaseController<ParentCompanyNameService, ParentCompanyNameEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

    }



}