package com.cool.modules.xhs.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R;
import com.cool.modules.xhs.entity.AchievementEntity;
import com.cool.modules.xhs.service.AchievementService;
import com.cool.modules.xhs.service.impl.AchievementServiceImpl;
import com.mybatisflex.core.query.QueryWrapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import com.cool.core.annotation.TokenIgnore;
import org.springframework.web.bind.annotation.RequestBody;

import java.math.BigDecimal;
import java.util.*;

/**
 * 小红书-拿点
 */
@Tag(name = "小红书-拿点", description = "小红书-拿点")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminAchievementController extends BaseController<AchievementService, AchievementEntity> {

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {


        QueryWrapper qw = QueryWrapper.create();

        if (requestParams.containsKey("cycle")) {
            qw.eq(AchievementEntity::getCycle, requestParams.getStr("cycle"));
        }

        setListOption(createOp().queryWrapper(qw));
        setPageOption(createOp().queryWrapper(qw));


    }

    /**
     * 初始化某个双月的策略模板
     */
    @PostMapping("/initCycle")
    @TokenIgnore
    public R initCycle(@org.springframework.web.bind.annotation.RequestBody JSONObject body) {
        String cycle = body.getStr("cycle");
        service.initCycle(cycle);
        return R.ok("初始化完成：" + cycle);
    }

    /**
     * 计算某个双月的业绩达成
     */
    @PostMapping("/calculate")
    @TokenIgnore
    public R calculate(@RequestBody JSONObject body) {

        String cycle = body.getStr("cycle");
        Double ratio = body.getDouble("spuRatio");

        // 若传入了 ratio，则更新 service 中的 spuRatio（避免空指针）
        if (ratio != null) {
            ((AchievementServiceImpl) service).spuRatio = ratio;
        }

        service.calculate(cycle);
        return R.ok("计算完成：" + cycle);
    }


    /**
     * 获取所有已存在的双月列表
     */
    @PostMapping ("/cycles")
    @TokenIgnore
    public R getCycles() {
        List<String> cycles = service.getDistinctCycles();
        return R.ok(cycles);
    }



    @PostMapping("/addCycle")
    @TokenIgnore
    public R addCycle(@RequestBody JSONObject body) {

        String cycle = body.getStr("cycle");
        BigDecimal targetAmount = body.getBigDecimal("targetAmount");

        if (cycle == null || targetAmount == null) {
            return R.error("cycle 与 targetAmount 不能为空");
        }

        service.addCycle(cycle, targetAmount);
        service.calculate(cycle);

        return R.ok("新增成功");
    }


    @PostMapping("/editCycle")
    @TokenIgnore
    public R editCycle(@RequestBody JSONObject body) {

        String cycle = body.getStr("cycle");
        BigDecimal targetAmount = body.getBigDecimal("targetAmount");

        if (cycle == null || targetAmount == null) {
            return R.error("cycle 与 targetAmount 不能为空");
        }

        service.editCycle(cycle, targetAmount);
        service.calculate(cycle);

        return R.ok("修改成功");
    }







}
