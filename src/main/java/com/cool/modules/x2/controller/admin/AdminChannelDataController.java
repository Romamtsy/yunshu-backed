package com.cool.modules.x2.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.x2.entity.ChannelDataEntity;
import com.cool.modules.x2.service.ChannelDataService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 小红书x2-渠道数据
 */
@Tag(name = "小红书x2-渠道数据", description = "小红书x2-渠道数据")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminChannelDataController extends BaseController<ChannelDataService, ChannelDataEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

    }
}