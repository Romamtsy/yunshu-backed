package com.cool.modules.xhs.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.xhs.entity.RealAchievementEntity;
import com.cool.modules.xhs.service.RealAchievementService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 小红书-真实拿点
 */
@Tag(name = "小红书-真实拿点", description = "小红书-真实拿点")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminRealAchievementController extends BaseController<RealAchievementService, RealAchievementEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

    }

    
}