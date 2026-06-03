package com.cool.modules.xhs.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.xhs.entity.profitEntity;
import com.cool.modules.xhs.service.profitService;
import org.springframework.web.bind.annotation.RequestBody;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;

import org.springframework.web.bind.annotation.PostMapping;
import com.cool.core.annotation.TokenIgnore;

import java.math.BigDecimal;
import java.util.Map;



/**
 * 小红书-利润表
 */
@Tag(name = "小红书-利润表", description = "小红书-利润表")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminprofitController extends BaseController<profitService, profitEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

    }

    /**
     * 手动重算双月利润表
     * ⚠️ 非 CRUD 接口，给按钮 / 定时任务 / 运维用
     */
    @PostMapping("/build")
    @TokenIgnore
    public void buildProfit() {
        service.buildProfit();
    }



    @PostMapping("/summary")
    @TokenIgnore
    public JSONObject summary() {

        // 直接使用 Service 层统一口径（含周期说明）
        Map<String, Object> data = service.summaryWithPeriod();

        return new JSONObject(data);
    }




    /**
     * 双月任务达成情况（看板用）
     */
    @PostMapping("/bimonthTaskProgress")
    @TokenIgnore
    public Object bimonthTaskProgress() {
        return service.bimonthTaskProgress();
    }

    @PostMapping("/bimonthTaskDetail")
    @TokenIgnore
    public Object bimonthTaskDetail(@RequestBody JSONObject body) {
        String bimonthPeriod = body.getStr("bimonthPeriod");
        return service.bimonthTaskDetail(bimonthPeriod);
    }

    @PostMapping("/consumeRank")
    @TokenIgnore
    public Object consumeRank(@RequestBody JSONObject body) {
        String type = body.getStr("type", "bimonth");
        return service.consumeRank(type);
    }


    @PostMapping("/consumeStructure")
    @TokenIgnore
    public Object consumeStructure() {
        return service.consumeStructure();
    }




}