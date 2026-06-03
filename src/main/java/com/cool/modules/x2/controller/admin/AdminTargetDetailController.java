package com.cool.modules.x2.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.PageResult;
import com.cool.core.request.R;
import com.cool.modules.general.service.TokenService;
import com.cool.modules.x2.entity.TargetDetailEntity;
import com.cool.modules.x2.service.*;
import com.cool.modules.x2.vo.*;
import com.mybatisflex.core.paginate.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;

/**
 * 小红书x2-品牌公司数据
 */
@Tag(name = "小红书x2-品牌公司数据", description = "小红书x2-品牌公司数据")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminTargetDetailController extends BaseController<TargetDetailService, TargetDetailEntity> {
    private PgyNoteDetailService pgyNoteDetailService;
    private UnbindNoteDetailService unbindNoteDetailService;
    private SPUDetailService sPUDetailService;
    private TokenService tokenService;

    public AdminTargetDetailController(TokenService tokenService, PgyNoteDetailService pgyNoteDetailService,
                                       UnbindNoteDetailService unbindNoteDetailService,SPUDetailService sPUDetailService) {
        this.pgyNoteDetailService  = pgyNoteDetailService;
        this.unbindNoteDetailService  = unbindNoteDetailService;
        this.sPUDetailService  = sPUDetailService;
        this.tokenService  = tokenService;
    }

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

    }

    @PostMapping("/getTargetDetailList")
    @Operation(summary = "小红书x2-获取品牌公司数据", description = "小红书x2-获取品牌公司数据")
    @TokenIgnore
    public R getTargetDetailList() throws Exception {
        service.getTargetDetailList();
        return R.ok();
    }

    @PostMapping("/getX2Base")
    @Operation(summary = "小红书x2-获取X2基础数据", description = "小红书x2-获取X2基础数据")
    @TokenIgnore
    public R getX2Base() throws Exception {

        // 刷新/获取 token/cookie
//        tokenService.xhsOauthGetToken("01614d2cace1008c56b579b09f6befbd");
        tokenService.xhsGetCookie();
        tokenService.xhsPgyGetCookie();

        // 获取数据源
        service.getTargetDetailList();                     // 获取品牌公司消耗数据
        pgyNoteDetailService.getPgyNoteListSync();         // 蒲公英笔记数据
        unbindNoteDetailService.getUnbindNoteDetailList(); // 获取解绑笔记监控详情
        sPUDetailService.getSPUDetailList();               // 获取SPU消耗数据详情
        // 推算数据
        countX2Base();
        return R.ok();
    }


    @PostMapping("/countX2Base")
    @Operation(summary = "小红书x2-计算X2基础推算数据", description = "小红书x2-计算X2基础推算数据")
    @TokenIgnore
    public R countX2Base() throws Exception {
        service.countX2Base();
        return R.ok();
    }

    @PostMapping("/syncPolicyLastUseDate")
    @Operation(summary = "同步末消数据", description = "小红书x2-同步末消数据")
    @TokenIgnore
    public R syncPolicyLastUseDate() throws Exception {
        service.syncPolicyLastUseDate();
        return R.ok();
    }

    @PostMapping("/TargetEffectiveCompanyPage")
    @Operation(summary = "小红书x2-有效客户数监测多维表", description = "小红书x2-有效客户数监测多维表")
    @TokenIgnore
    public R<PageResult<TargetEffectiveCompanyPageVo>> TargetEffectiveCompanyPage(@RequestAttribute() JSONObject requestParams) {
        // 转换请求参数
        Integer page = requestParams.getInt("page", 1);
        Integer size = requestParams.getInt("size", 20);
        if (requestParams.getBool("isExport")){
            size = 99999;
        }
        Page pageResult = service.TargetEffectiveCompanyPage(requestParams,new Page<>(page, size));

        return R.ok(pageResult(pageResult));
    }

    @PostMapping("/TargetJjAmountPage")
    @Operation(summary = "小红书x2-有效消耗监测多维表日维度", description = "小红书x2-有效消耗监测多维表日维度")
    @TokenIgnore
    public R<PageResult<TargetJjAmountPageVo>> TargetJjAmountPage(@RequestAttribute JSONObject requestParams) {

        Integer page = requestParams.getInt("page", 1);
        Integer size = requestParams.getInt("size", 20);

        if (requestParams.getBool("isExport")) {
            size = 99999;
        }

        Page pageResult =
                service.TargetJjAmountPage(requestParams, new Page<>(page, size));

        return R.ok(pageResult(pageResult));
    }

    @PostMapping("/liveCostPage")
    @Operation(summary = "电商-直播消耗监测多维表")
    public R<PageResult<TargetLiveCostPageVo>> liveCostPage(
            @RequestAttribute JSONObject requestParams) {

        Integer page = requestParams.getInt("page", 1);
        Integer size = requestParams.getInt("size", 20);

        if (requestParams.getBool("isExport")) {
            size = 99999;
        }

        Page<TargetLiveCostPageVo> p = Page.of(page, size);

        Page data = service.liveCostPage(requestParams, p);

        return R.ok(pageResult(data));
    }


    @PostMapping("/retentionPage")
    @Operation(summary = "客户有效留存报表")
    public R<PageResult<EffectiveRetentionVo>> retentionPage(@RequestAttribute JSONObject requestParams) {

        Integer page = requestParams.getInt("page", 1);
        Integer size = requestParams.getInt("size", 20);

        Page<EffectiveRetentionVo> p = Page.of(page, size);

        Page data = service.retentionPage(requestParams, p);

        return R.ok(pageResult(data));
    }

}