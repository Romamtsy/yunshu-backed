package com.cool.modules.xhs.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.xhs.entity.ManagementEntity;
import com.cool.modules.xhs.service.ManagementService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import com.cool.core.request.R;
import org.springframework.web.bind.annotation.PostMapping;
import com.cool.core.annotation.TokenIgnore;
import io.swagger.v3.oas.annotations.Operation;




/**
 * 小红书-用户管理表
 */
@Tag(name = "小红书-用户管理表", description = "小红书-用户管理表")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminManagementController extends BaseController<ManagementService, ManagementEntity> {
    @Override
    @TokenIgnore
    protected void init(HttpServletRequest request, JSONObject requestParams) {

        var qw = com.mybatisflex.core.query.QueryWrapper.create();

        // 模糊
        qw.like(ManagementEntity::getCustomer, requestParams.getStr("customer"));
        qw.like(ManagementEntity::getCustomerGroup, requestParams.getStr("customerGroup"));
        qw.like(ManagementEntity::getAccountChannel, requestParams.getStr("accountChannel"));
        qw.like(ManagementEntity::getUsername, requestParams.getStr("username"));

        // 精确
        if (requestParams.get("assigned") != null) {
            qw.eq(ManagementEntity::getAssigned, requestParams.getInt("assigned"));
        }

        if (requestParams.get("isOur") != null) {
            qw.eq(ManagementEntity::getIsOur, requestParams.getInt("isOur"));
        }


        if (requestParams.get("weekStatusFilter") != null) {
            String target = ": " + requestParams.getInt("weekStatusFilter");
            qw.like(ManagementEntity::getWeekStatusJson, target);
        }

        setPageOption(createOp().queryWrapper(qw));
    }


    @PostMapping("/sync")
    @Operation(summary = "小红书-同步用户列表", description = "从合作平台同步用户管理数据")
    @TokenIgnore // 如果你想让前端不登录也能调就加
    public R sync() {
        service.syncUserManagement();
        return R.ok("同步任务已触发");
    }

    @PostMapping("/updateWeekStatus")
    @Operation(summary = "更新某一周的认证状态")
    @TokenIgnore
    public R updateWeekStatus(@org.springframework.web.bind.annotation.RequestBody cn.hutool.json.JSONObject body) {

        String userId = body.getStr("userId");
        String weekKey = body.getStr("weekKey");
        Integer weekValue = body.getInt("weekValue");

        service.updateWeekStatus(userId, weekKey, weekValue);

        return R.ok("更新成功");
    }


}