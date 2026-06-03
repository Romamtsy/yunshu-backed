package com.cool.modules.xhs.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.xhs.entity.UserEntity;
import com.cool.modules.xhs.service.UserService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import com.cool.core.annotation.TokenIgnore;
/**
 * 小红书-客户信息表
 */
@Tag(name = "小红书-客户信息表", description = "小红书-客户信息表")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminUserController extends BaseController<UserService, UserEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {}


    /**
     * 手动触发同步子账户
     */
    @PostMapping("/sync")
    @TokenIgnore
    public Object sync() {
        int count = service.syncSubAccounts();

        JSONObject resp = new JSONObject();
        resp.set("message", "同步成功");
        resp.set("count", count);

        return resp; // CoolAdmin 自动处理返回结构
    }


}