package com.cool.modules.xhs.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.xhs.entity.BimonthlyGoalEntity;
import com.cool.modules.xhs.service.BimonthlyGoalService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;

import java.math.BigDecimal;

/**
 * 小红书-双月目标配置
 */
@Tag(name = "小红书-双月目标配置", description = "小红书-双月目标配置")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminBimonthlyGoalController extends BaseController<BimonthlyGoalService, BimonthlyGoalEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

    }

    @PostMapping("/saveBimonthTarget")
    @TokenIgnore
    public void saveBimonthTarget(@org.springframework.web.bind.annotation.RequestBody JSONObject body) {

        String bimonthPeriod = body.getStr("bimonthPeriod");
        BigDecimal target = body.getBigDecimal("target");

        service.saveOrUpdateTarget(bimonthPeriod, target);
    }




}