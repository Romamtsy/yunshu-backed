package com.cool.modules.account.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.PageResult;
import com.cool.core.request.R;
import com.cool.modules.account.entity.AccountMonitorEntity;
import com.cool.modules.account.service.AccountMonitorService;
import com.cool.modules.account.vo.AccountMonitorMonthVo;
import com.cool.modules.account.vo.AccountMonitorTagCompareVo;
import com.cool.modules.metadata.service.MetadataInfoService;
import com.cool.modules.metamodel.service.MetamodelAttributeService;
import com.cool.modules.metamodel.service.MetamodelInfoService;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;
import com.mybatisflex.core.row.Row;
import io.micrometer.common.util.StringUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.util.Map;

import static com.cool.modules.account.entity.table.AccountMonitorEntityTableDef.ACCOUNT_MONITOR_ENTITY;

/**
 * 客户监控
 */
@Tag(name = "客户监控", description = "客户监控")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminAccountMonitorController extends BaseController<AccountMonitorService, AccountMonitorEntity> {
    private AccountMonitorService accountMonitorService;

    public AdminAccountMonitorController(AccountMonitorService accountMonitorService,RestTemplate restTemplate,MetadataInfoService metadataInfoService) {
        this.accountMonitorService  = accountMonitorService;
    }

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
        // 初始化逻辑
        setPageOption(createOp()
                .fieldEq(ACCOUNT_MONITOR_ENTITY.GET_DATE,ACCOUNT_MONITOR_ENTITY.OPERATION_TAG)
                .keyWordLikeFields(ACCOUNT_MONITOR_ENTITY.ACCOUNT_ID));
    }

    @PostMapping("/saveAccountDay")
    @Operation(summary = "更新客户日均数据", description = "更新客户日均数据")
    @TokenIgnore
    public R saveAccountDay() throws Exception {
        return accountMonitorService.saveAccountDay();
    }

    @PostMapping("/saveAccountDayTime")
    @Operation(summary = "更新客户日均数据 - 时间跨度", description = "更新客户日均数据 - 时间跨度")
    @TokenIgnore
    public R saveAccountDayTime() throws Exception {
        return accountMonitorService.saveAccountDayTime();
    }

    @PostMapping("/monthPage")
    @Operation(summary = "客户账户(月度)-分页", description = "客户监测(月度)-分页")
    @TokenIgnore
    public R<PageResult<AccountMonitorMonthVo>> monthPage(@RequestAttribute() JSONObject requestParams) {
        // 转换请求参数
        Integer page = requestParams.getInt("page", 1);
        Integer size = requestParams.getInt("size", 20);
        if (requestParams.getBool("isExport")){
            size = 9999;
        }
        Page pageResult = accountMonitorService.monthPage(requestParams,new Page<>(page, size));

        return R.ok(pageResult(pageResult));
    }


    @PostMapping("/monthUnqualifiedPage")
    @Operation(summary = "客户账户(使用率不合格账户)-分页", description = "客户监测(使用率不合格账户)-分页")
    @TokenIgnore
    public R<PageResult<AccountMonitorMonthVo>> monthUnqualifiedPage(@RequestAttribute() JSONObject requestParams) {
        // 转换请求参数
        Integer page = requestParams.getInt("page", 1);
        Integer size = requestParams.getInt("size", 20);
        if (requestParams.getBool("isExport")){
            size = 9999;
        }
        Page pageResult = accountMonitorService.monthUnqualifiedPage(requestParams,new Page<>(page, size));

        return R.ok(pageResult(pageResult));
    }

    @PostMapping("/monthOperationRatioLowPage")
    @Operation(summary = "客户账户(自运营低)-分页", description = "客户监测(使用率不合格账户)-分页")
    @TokenIgnore
    public R<PageResult<AccountMonitorMonthVo>> monthOperationRatioLowPage(@RequestAttribute() JSONObject requestParams) {
        // 转换请求参数
        Integer page = requestParams.getInt("page", 1);
        Integer size = requestParams.getInt("size", 20);
        if (requestParams.getBool("isExport")){
            size = 9999;
        }
        Page pageResult = accountMonitorService.monthOperationRatioLowPage(requestParams,new Page<>(page, size));

        return R.ok(pageResult(pageResult));
    }

    @PostMapping("/monthOperationTagComparePage")
    @Operation(summary = "客户账户-标签偏差(上月)-分页", description = "客户监测标签偏差(上月)-分页")
    @TokenIgnore
    public R<PageResult<AccountMonitorTagCompareVo>> monthOperationTagComparePage(@RequestAttribute() JSONObject requestParams) {
        // 转换请求参数
        Integer page = requestParams.getInt("page", 1);
        Integer size = requestParams.getInt("size", 20);
        if (requestParams.getBool("isExport")){
            size = 9999;
        }
        Page pageResult = accountMonitorService.monthOperationTagComparePage(requestParams,new Page<>(page, size));

        return R.ok(pageResult(pageResult));
    }

    @PostMapping("/monthUseStat")
    @Operation(summary = "客户账户-标签统计", description = "客户监测标签偏差")
    @TokenIgnore
    public R<com.alibaba.fastjson2.JSONObject> monthUseStat(@RequestAttribute() JSONObject requestParams) {
        com.alibaba.fastjson2.JSONObject jsonObject = accountMonitorService.monthUseStat(requestParams);

        return R.ok(jsonObject);
    }

    @PostMapping("/pushUseRateForFeiShu")
    @Operation(summary = "客户账户-使用率巡查推送", description = "客户账户-使用率巡查推送")
    @TokenIgnore
    public R pushUseRateForFeiShu() throws Exception {
        accountMonitorService.pushUseRateForFeiShu();
        return R.ok();
    }

    @PostMapping("/syncBiddingCost")
    @Operation(summary = "客户账户-同步竞价消耗", description = "客户账户-同步竞价消耗")
    @TokenIgnore
    public R syncBiddingCost() throws Exception {
        accountMonitorService.syncBiddingCost();
        return R.ok();
    }



}