package com.cool.modules.tiktok.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R;
import com.cool.modules.tiktok.entity.BasicDataEntity;
import com.cool.modules.tiktok.service.BasicDataService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import com.cool.core.annotation.TokenIgnore;
import org.springframework.web.bind.annotation.RequestBody;

import cn.hutool.core.util.StrUtil;
import com.mybatisflex.core.query.QueryWrapper;

import static com.cool.modules.tiktok.entity.table.BasicDataEntityTableDef.BASIC_DATA_ENTITY;

@Tag(name = "抖音-基础数据表", description = "抖音-基础数据表")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminBasicDataController extends BaseController<BasicDataService, BasicDataEntity> {

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
        // 这一块的查询构建逻辑（LIKE, EQ, 范围等）请保留你原本的代码，无需改动
        JSONObject params = requestParams.getJSONObject("body") != null ? requestParams.getJSONObject("body") : requestParams;
        QueryWrapper qw = QueryWrapper.create();

        setPageOption(
                createOp()
                        .keyWordLikeFields(
                                BASIC_DATA_ENTITY.CUSTOMER_NAME,
                                BASIC_DATA_ENTITY.ACCOUNT_NAME,
                                BASIC_DATA_ENTITY.FIRST_CLASS,
                                BASIC_DATA_ENTITY.SECOND_CLASS,
                                BASIC_DATA_ENTITY.TAG,
                                BASIC_DATA_ENTITY.BIDDING_CATEGORY
                        )
                        .fieldEq(
                                BASIC_DATA_ENTITY.COMPANY_BELONG,
                                BASIC_DATA_ENTITY.ACCOUNT_TYPE,
                                BASIC_DATA_ENTITY.YEAR,
                                BASIC_DATA_ENTITY.MONTH,
                                BASIC_DATA_ENTITY.QUARTER,
                                BASIC_DATA_ENTITY.ACCOUNT_ID,
                                BASIC_DATA_ENTITY.PARENT_ID,
                                BASIC_DATA_ENTITY.ADVERTISER_ID
                        )
                        .queryWrapper(qw)
        );
    }

    @PostMapping("/build")
    @TokenIgnore
    public R<?> build() {
        service.buildBaseData();
        return R.ok("抖音宽表构建成功 ✅");
    }

    @PostMapping("/updateDaily")
    @TokenIgnore
    public R<?> updateDaily() {
        service.updateDailyBaseData();
        return R.ok("✅ 昨日基础数据已更新");
    }

    // ⛔ 注意：platformMoney 已经去掉了 @RequestBody 传参
    @PostMapping("/platformMoney")
    @TokenIgnore
    public R<?> platformMoney() {
        return R.ok(service.getPlatformMoney());
    }

    @PostMapping("/weeklyStats")
    @TokenIgnore
    public R<?> weeklyStats(@RequestBody JSONObject body) {
        return R.ok(service.getWeeklyStats(body.getStr("companyBelong")));
    }

    @PostMapping("/weeklyTrend")
    @TokenIgnore
    public R<?> weeklyTrend(@RequestBody JSONObject body) {
        return R.ok(service.getWeeklyTrend(body.getStr("companyBelong")));
    }

    @PostMapping("/monthlyFocus")
    @TokenIgnore
    public R<?> monthlyFocus(@RequestBody JSONObject body) {
        return R.ok(service.getMonthlyFocus(body.getStr("companyBelong")));
    }

    @PostMapping("/incentiveStats")
    @TokenIgnore
    public R<?> incentiveStats(@RequestBody JSONObject body) {
        return R.ok(service.getIncentiveStats(body.getStr("companyBelong")));
    }

    @PostMapping("/range")
    @TokenIgnore
    public R<?> range() {
        return R.ok(service.getDateRange());
    }

    @PostMapping("/summary")
    @TokenIgnore
    public R<?> summary(@RequestBody JSONObject body) {
        return R.ok(service.getSummary(body));
    }
}