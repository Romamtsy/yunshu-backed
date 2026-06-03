package com.cool.modules.riskcontrol.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.PageResult;
import com.cool.core.request.R;
import com.cool.modules.account.vo.AccountMonitorMonthVo;
import com.cool.modules.metadata.service.MetadataInfoService;
import com.cool.modules.riskcontrol.entity.RiskControlInfoEntity;
import com.cool.modules.riskcontrol.service.RiskControlInfoService;
import com.cool.modules.riskcontrol.vo.RiskControlVo;
import com.mybatisflex.core.paginate.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;

import java.util.List;

/**
 * 风控管理-内容管理
 */
@Tag(name = "风控管理-内容管理", description = "风控管理-内容管理")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminRiskControlInfoController extends BaseController<RiskControlInfoService, RiskControlInfoEntity> {

    private RiskControlInfoService riskControlInfoService;

    public AdminRiskControlInfoController(RiskControlInfoService riskControlInfoService) {
        this.riskControlInfoService  = riskControlInfoService;
    }


    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

    }

    @GetMapping("/openMaterialAudit")
    @Operation(summary = "广告素材预审", description = "广告素材预审")
    @TokenIgnore
    public R openMaterialAudit() throws Exception {
        riskControlInfoService.openMaterialAudit();
//        System.out.println(requestParams);
        return R.ok();
    }

    @GetMapping("/auditResults")
    @Operation(summary = "广告素材预审结果", description = "更新 计划/广告 + 素材 元数据")
    @TokenIgnore
    public R auditResults() throws Exception {
        riskControlInfoService.auditResults();
        return R.ok();
    }

    @GetMapping("/manualOpenMaterialAudit")
    @Operation(summary = "本地素材手动预审", description = "更新 计划/广告 + 素材 元数据")
    @TokenIgnore
    public R manualOpenMaterialAudit(@RequestAttribute() JSONObject requestParams) throws Exception {
        riskControlInfoService.openMaterialAudit();
        System.out.println(requestParams);
        return R.ok();
    }

    @GetMapping("/getScoreTotal")
    @Operation(summary = "获取违规积分", description = "获取违规积分")
    @TokenIgnore
    public R getScoreTotal() throws Exception {
        riskControlInfoService.getScoreTotal();
        return R.ok();
    }

    @GetMapping("/manualAuditResults")
    @Operation(summary = "本地素材手动获取预审结果", description = "更新 计划/广告 + 素材 元数据")
    @TokenIgnore
    public R manualAuditResults() throws Exception {
        riskControlInfoService.auditResults();
        return R.ok();
    }

    @PostMapping("/riskControlAmPage")
    @Operation(summary = "素材AM-分页", description = "素材AM-分页")
    public R<PageResult<RiskControlVo>> riskControlAmPage(@RequestAttribute() JSONObject requestParams) {
        // 转换请求参数
        Integer page = requestParams.getInt("page", 1);
        Integer size = requestParams.getInt("size", 20);
        if (requestParams.getBool("isExport")){
            size = 99999;
        }
        Page pageResult = riskControlInfoService.riskControlAmPage(requestParams,new Page<>(page, size));

        return R.ok(pageResult(pageResult));
    }

    @PostMapping("/riskControlReviewPage")
    @Operation(summary = "素材巡审-分页", description = "素材巡审-分页")
    public R<PageResult<RiskControlVo>> riskControlReviewPage(@RequestAttribute() JSONObject requestParams) {
        // 转换请求参数
        Integer page = requestParams.getInt("page", 1);
        Integer size = requestParams.getInt("size", 20);
        if (requestParams.getBool("isExport")){
            size = 99999;
        }
        Page pageResult = riskControlInfoService.riskControlReviewPage(requestParams,new Page<>(page, size));

        return R.ok(pageResult(pageResult));
    }

    @PostMapping("/riskControlCompanyPage")
    @Operation(summary = "公司本地素材-分页", description = "公司本地素材-分页")
    public R<PageResult<RiskControlVo>> riskControlCompanyPage(@RequestAttribute() JSONObject requestParams) {
        // 转换请求参数
        Integer page = requestParams.getInt("page", 1);
        Integer size = requestParams.getInt("size", 20);
        Page pageResult = riskControlInfoService.riskControlCompanyPage(requestParams,new Page<>(page, size));

        return R.ok(pageResult(pageResult));
    }


    @PostMapping("/getMeta")
    @Operation(summary = "获取元数据属性", description = "获取元数据属性")
    @TokenIgnore
    public R getMeta() {

        riskControlInfoService.getCreateTime();

        return R.ok();
    }



}