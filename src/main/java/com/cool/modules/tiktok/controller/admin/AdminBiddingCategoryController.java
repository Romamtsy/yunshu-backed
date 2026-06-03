package com.cool.modules.tiktok.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.tiktok.entity.BiddingCategoryEntity;
import com.cool.modules.tiktok.service.BiddingCategoryService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 抖音经分-竞价类别表
 */
@Tag(name = "抖音经分-竞价类别表", description = "抖音经分-竞价类别表")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminBiddingCategoryController extends BaseController<BiddingCategoryService, BiddingCategoryEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

    }
}