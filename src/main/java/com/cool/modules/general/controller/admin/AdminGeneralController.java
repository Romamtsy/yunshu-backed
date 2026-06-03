package com.cool.modules.general.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R;
import com.cool.modules.general.entity.GeneralEntity;
import com.cool.modules.general.service.GeneralService;
import com.cool.modules.general.service.TokenService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 通用模块
 */
@Tag(name = "通用模块", description = "通用模块")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminGeneralController extends BaseController<GeneralService, GeneralEntity> {
    private GeneralService generalService;
    private TokenService tokenService;

    public AdminGeneralController(GeneralService generalService, TokenService tokenService) {
        this.generalService  = generalService;
        this.tokenService  = tokenService;
    }

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

    }

    @PostMapping("/updateDepartmentFeiShu")
    @Operation(summary = "飞书更新部门信息", description = "飞书更新部门信息")
    @TokenIgnore
    public R updateDepartmentFeiShu() throws Exception {
        generalService.updateDepartmentFeiShu();
        generalService.updateJobFeiShu();
        generalService.updatePersonFeiShu();
        return R.ok();
    }

    @PostMapping("/ocGetToken")
    @Operation(summary = "巨量引擎-获取token", description = "巨量引擎-获取token")
    @TokenIgnore
    public R ocGetToken(
            @RequestParam(name = "qianchuan_auth_code") String qianchuanAuthCode,
            @RequestParam(name = "ad_auth_code") String adAuthCode
    ) throws Exception {
        tokenService.getAccessToken("qianchuan",qianchuanAuthCode);
        tokenService.getAccessToken("ad",adAuthCode);
        return R.ok();
    }

    @PostMapping("/ocRefreshToken")
    @Operation(summary = "巨量引擎-刷新token", description = "巨量引擎-刷新token")
    @TokenIgnore
    public R ocRefreshToken() throws Exception {
        tokenService.refreshToken("qianchuan");
        tokenService.refreshToken("ad");
        return R.ok();
    }

    @PostMapping("/xhsGetCookie")
    @Operation(summary = "小红书-获取Cookie", description = "小红书-获取Cookie")
    @TokenIgnore
    public R xhsGetCookie() throws Exception {
        tokenService.xhsGetCookie();
        return R.ok();
    }

    @PostMapping("/xhsPgyGetCookie")
    @Operation(summary = "小红书-获取蒲公英Cookie", description = "小红书-获取蒲公英Cookie")
    @TokenIgnore
    public R xhsPgyGetCookie() throws Exception {
        tokenService.xhsPgyGetCookie();
        return R.ok();
    }

    @PostMapping("/xhsGetChengfengToken")
    @Operation(summary = "小红书-获取乘风平台Token", description = "小红书-获取乘风平台Token")
    @TokenIgnore
    public R xhsGetChengfengToken() throws Exception {
        tokenService.xhsGetChengfengToken();
        return R.ok();
    }



    @PostMapping("/xhsOauthGetToken")
    @Operation(summary = "小红书OAuth-获取token", description = "小红书OAuth-通过auth_code换取access_token")
    @TokenIgnore
    public R xhsOauthGetToken(
            @RequestParam("auth_code") String authCode
    ) throws Exception {
        tokenService.xhsOauthGetToken(authCode);
        return R.ok();
    }



    @PostMapping("/xhsOauthRefreshToken")
    @Operation(summary = "小红书OAuth-刷新token", description = "小红书OAuth-通过refresh_token刷新access_token")
    @TokenIgnore
    public R xhsOauthRefreshToken() throws Exception {
        tokenService.xhsOauthRefreshToken();
        return R.ok();
    }



}