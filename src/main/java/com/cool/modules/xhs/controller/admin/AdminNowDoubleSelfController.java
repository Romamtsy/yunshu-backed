package com.cool.modules.xhs.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.xhs.entity.NowDoubleSelfEntity;
import com.cool.modules.xhs.service.NowDoubleSelfService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import io.swagger.v3.oas.annotations.Operation;
import com.cool.core.request.R;
import com.cool.core.annotation.TokenIgnore;

import java.math.BigDecimal;
import java.util.List;


/**
 * 小红书-双月自运营率表
 */
@Tag(name = "小红书-双月自运营率表", description = "小红书-双月自运营率表")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminNowDoubleSelfController extends BaseController<NowDoubleSelfService, NowDoubleSelfEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

        var qw = com.mybatisflex.core.query.QueryWrapper.create();

        // ===============================
        // 精确匹配
        // ===============================
        String platform = requestParams.getStr("platform");
        if (platform != null && !platform.isEmpty()) {
            qw.eq("platform", platform);
        }

        String belongMonth = requestParams.getStr("belongMonth");
        if (belongMonth != null && !belongMonth.isEmpty()) {
            qw.eq("belong_month", belongMonth);
        }

        String tag = requestParams.getStr("tag");
        if (tag != null && !tag.isEmpty()) {
            qw.eq("tag", tag);
        }

        // ===============================
        // 模糊匹配
        // ===============================
        String subAccountId = requestParams.getStr("subAccountId");
        if (subAccountId != null && !subAccountId.isEmpty()) {
            qw.like("sub_account_id", subAccountId);
        }

        String subAccountName = requestParams.getStr("subAccountName");
        if (subAccountName != null && !subAccountName.isEmpty()) {
            qw.like("sub_account_name", subAccountName);
        }

        String advertiserName = requestParams.getStr("advertiserName");
        if (advertiserName != null && !advertiserName.isEmpty()) {
            qw.like("advertiser_name", advertiserName);
        }

        String secondLevelName = requestParams.getStr("secondLevelName");
        if (secondLevelName != null && !secondLevelName.isEmpty()) {
            qw.like("second_level_name", secondLevelName);
        }
        // ===============================
// 二代名称状态筛选（EMPTY / HAS）
// ===============================
        String secondLevelNameStatus = requestParams.getStr("secondLevelNameStatus");

        if ("EMPTY".equals(secondLevelNameStatus)) {
            // 二代名称为空：NULL 或 ''
            qw.and("(second_level_name IS NULL OR second_level_name = '')");
        }

        if ("HAS".equals(secondLevelNameStatus)) {
            // 二代名称不为空
            qw.and("(second_level_name IS NOT NULL AND second_level_name <> '')");
        }



        // ===============================
        // 数值范围筛选
        // ===============================
        var selfOperateCountMin = requestParams.getBigDecimal("selfOperateCountMin");
        var selfOperateCountMax = requestParams.getBigDecimal("selfOperateCountMax");
        if (selfOperateCountMin != null) qw.ge("self_operate_count", selfOperateCountMin);
        if (selfOperateCountMax != null) qw.le("self_operate_count", selfOperateCountMax);

        var internalOperateCountMin = requestParams.getBigDecimal("internalOperateCountMin");
        var internalOperateCountMax = requestParams.getBigDecimal("internalOperateCountMax");
        if (internalOperateCountMin != null) qw.ge("internal_operate_count", internalOperateCountMin);
        if (internalOperateCountMax != null) qw.le("internal_operate_count", internalOperateCountMax);

        var totalOperateCountMin = requestParams.getBigDecimal("totalOperateCountMin");
        var totalOperateCountMax = requestParams.getBigDecimal("totalOperateCountMax");
        if (totalOperateCountMin != null) qw.ge("total_operate_count", totalOperateCountMin);
        if (totalOperateCountMax != null) qw.le("total_operate_count", totalOperateCountMax);

        // 使用率（百分比转小数）
        var usageRateMin = requestParams.getBigDecimal("usageRateMin");
        var usageRateMax = requestParams.getBigDecimal("usageRateMax");
        if (usageRateMin != null) qw.ge("usage_rate", usageRateMin.divide(new BigDecimal("100")));
        if (usageRateMax != null) qw.le("usage_rate", usageRateMax.divide(new BigDecimal("100")));

        // 自运营率
        var selfOperateRateMin = requestParams.getBigDecimal("selfOperateRateMin");
        var selfOperateRateMax = requestParams.getBigDecimal("selfOperateRateMax");
        if (selfOperateRateMin != null) qw.ge("self_operate_rate", selfOperateRateMin.divide(new BigDecimal("100")));
        if (selfOperateRateMax != null) qw.le("self_operate_rate", selfOperateRateMax.divide(new BigDecimal("100")));

        // 消耗范围
        var consumeMin = requestParams.getBigDecimal("consumeMin");
        var consumeMax = requestParams.getBigDecimal("consumeMax");
        if (consumeMin != null) qw.ge("consume", consumeMin);
        if (consumeMax != null) qw.le("consume", consumeMax);

        // 消耗占比
        var consumeRateMin = requestParams.getBigDecimal("consumeRateMin");
        var consumeRateMax = requestParams.getBigDecimal("consumeRateMax");
        if (consumeRateMin != null) qw.ge("consume_rate", consumeRateMin.divide(new BigDecimal("100")));
        if (consumeRateMax != null) qw.le("consume_rate", consumeRateMax.divide(new BigDecimal("100")));

        // ===============================
        // ⭐ 只处理消费字段的全量排序 ⭐
        // ===============================
        String prop = requestParams.getStr("prop");
        String order = requestParams.getStr("order");   // ascend / descend

        if ("consume".equals(prop) && order != null) {
            if ("descend".equals(order)) {
                qw.orderBy("consume", false);
            } else {
                qw.orderBy("consume", true);
            }
        }

        // ===============================
        // ⭐ setPageOption（只能出现一次）
        // ===============================
        setPageOption(createOp().queryWrapper(qw));

    }

    /**
     * 全量同步双月统计数据
     *
     * 最终路由（CoolAdmin 自动生成路径，请按构建器显示为准）：
     *   POST http://localhost:8001/admin/xhs/now/double/self/sync
     */
    @PostMapping("/sync")
    @Operation(summary = "全量同步双月自运营统计", description = "从四张原始明细表聚合生成双月自运营汇总表")
    @TokenIgnore // 若你不想免登录访问，可删掉
    public R sync() {
        service.syncAll();
        return R.ok("双月自运营率全量同步任务已完成");
    }

    @PostMapping("/belongMonthList")
    @Operation(summary = "获取所属双月列表", description = "从自运营监测汇总表动态获取已有所属双月")
    @TokenIgnore
    public R<List<String>> belongMonthList() {
        return R.ok(service.belongMonthList());
    }

    @PostMapping("/doubleMonthList")
    @Operation(summary = "获取所属双月列表", description = "兼容前端 doubleMonthList 命名")
    @TokenIgnore
    public R<List<String>> doubleMonthList() {
        return R.ok(service.belongMonthList());
    }

}
