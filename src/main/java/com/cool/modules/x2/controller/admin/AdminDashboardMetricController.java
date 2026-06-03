package com.cool.modules.x2.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R;
import com.cool.modules.x2.entity.DashboardMetricEntity;
import com.cool.modules.x2.service.DashboardMetricService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/**
 * 小红书x2-总表
 */
@Tag(name = "小红书x2-总表", description = "小红书x2-总表")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminDashboardMetricController extends BaseController<DashboardMetricService, DashboardMetricEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

    }


    @PostMapping("/overview")
    @Operation(summary = "总表")
    public R<List<DashboardMetricEntity>> overview(@RequestAttribute JSONObject requestParams) {

        String doubleMonth = requestParams.getStr("doubleMonth");

        return R.ok(service.overview(doubleMonth));
    }

    /**
     * 更新单条指标（actualValue / ranking）
     */
    @PostMapping("/updateOne")
    public R updateOne(@RequestBody DashboardMetricEntity dto) {
        service.updateOne(dto);
        return R.ok();
    }
}