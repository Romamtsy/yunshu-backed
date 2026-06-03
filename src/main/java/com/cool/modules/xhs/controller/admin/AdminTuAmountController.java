package com.cool.modules.xhs.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.xhs.entity.TuAmountEntity;
import com.cool.modules.xhs.service.TuAmountService;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import com.cool.core.annotation.TokenIgnore;

import com.cool.core.request.R;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;


/**
 * 小红书-真实吐点
 */
@Tag(name = "小红书-真实吐点", description = "小红书-真实吐点")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminTuAmountController extends BaseController<TuAmountService, TuAmountEntity> {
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

        String virtualSellerId = requestParams.getStr("virtualSellerId");
        if (virtualSellerId != null && !virtualSellerId.isEmpty()) {
            qw.eq("virtual_seller_id", virtualSellerId);
        }

        // ===============================
        // 模糊匹配
        // ===============================

        String dateKey = requestParams.getStr("dateKey");
        if (dateKey != null && !dateKey.isEmpty()) {

            dateKey = dateKey.trim();

            // 年份
            if (dateKey.matches("^\\d{4}$")) {
                qw.between("date_key",
                        dateKey + "-01-01",
                        dateKey + "-12-31");
            }
            // 年月：2025-02
            else if (dateKey.matches("^\\d{4}-\\d{2}$")) {
                qw.between("date_key",
                        dateKey + "-01",
                        dateKey + "-31");
            }
            // 完整日期：2025-02-24
            else if (dateKey.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
                qw.eq("date_key", dateKey);
            }
        }


        String brandCompanyName = requestParams.getStr("brandCompanyName");
        if (brandCompanyName != null && !brandCompanyName.isEmpty()) {
            qw.like("brand_company_name", brandCompanyName);
        }

        String virtualSellerName = requestParams.getStr("virtualSellerName");
        if (virtualSellerName != null && !virtualSellerName.isEmpty()) {
            qw.like("virtual_seller_name", virtualSellerName);
        }

        String industry = requestParams.getStr("industry");
        if (industry != null && !industry.isEmpty()) {
            qw.like("industry", industry);
        }

        // ===============================
        // 数值范围筛选
        // ===============================
        var costMin = requestParams.getBigDecimal("costMin");
        var costMax = requestParams.getBigDecimal("costMax");
        if (costMin != null) qw.ge("cost", costMin);
        if (costMax != null) qw.le("cost", costMax);

        var rebateAmountMin = requestParams.getBigDecimal("rebateAmountMin");
        var rebateAmountMax = requestParams.getBigDecimal("rebateAmountMax");
        if (rebateAmountMin != null) qw.ge("rebate_amount", rebateAmountMin);
        if (rebateAmountMax != null) qw.le("rebate_amount", rebateAmountMax);

        var biMonthRebateAmountMin = requestParams.getBigDecimal("biMonthRebateAmountMin");
        var biMonthRebateAmountMax = requestParams.getBigDecimal("biMonthRebateAmountMax");
        if (biMonthRebateAmountMin != null) qw.ge("bi_month_rebate_amount", biMonthRebateAmountMin);
        if (biMonthRebateAmountMax != null) qw.le("bi_month_rebate_amount", biMonthRebateAmountMax);

        var totalAmountMin = requestParams.getBigDecimal("totalAmountMin");
        var totalAmountMax = requestParams.getBigDecimal("totalAmountMax");
        if (totalAmountMin != null) qw.ge("total_amount", totalAmountMin);
        if (totalAmountMax != null) qw.le("total_amount", totalAmountMax);

        // ===============================
        // ⭐ 排序处理（和 NowDoubleSelf 一模一样）
        // ===============================
        String prop = requestParams.getStr("prop");
        String order = requestParams.getStr("order"); // ascend / descend

        if (prop != null && order != null) {
            boolean asc = "ascend".equals(order);

            switch (prop) {
                case "cost" -> qw.orderBy("cost", asc);
                case "rebateAmount" -> qw.orderBy("rebate_amount", asc);
                case "biMonthRebateAmount" -> qw.orderBy("bi_month_rebate_amount", asc);
                case "totalAmount" -> qw.orderBy("total_amount", asc);
                case "createTime" -> qw.orderBy("create_time", asc);
                default -> {
                    // 不支持的字段，忽略（防 SQL 注入）
                }
            }
        }

        // ===============================
        // ⭐ 必须且只能一次
        // ===============================
        setPageOption(createOp().queryWrapper(qw));
    }

    @PostMapping("/settle")
    @TokenIgnore
    public R<Void> settleAll() {
        service.settleAll();
        return R.ok();
    }

    @PostMapping("/settleone")
    @TokenIgnore
    public R<Void> settleOne(@RequestParam("virtualSellerId") String virtualSellerId) {
        service.settleOne(virtualSellerId);
        return R.ok();
    }


    @PostMapping("/summary")
    @TokenIgnore
    public R<?> summary(@org.springframework.web.bind.annotation.RequestBody JSONObject body) {

        // 兼容：前端有时包一层 body
        JSONObject params = body.getJSONObject("body") != null ? body.getJSONObject("body") : body;

        // 🔧 关键：trim（你日志里 dateKey 前面就有空格）
        String dateKey = params.getStr("dateKey");
        if (dateKey != null) {
            params.set("dateKey", dateKey.trim());
        }

        String brandCompanyName = params.getStr("brandCompanyName");
        if (brandCompanyName != null) {
            params.set("brandCompanyName", brandCompanyName.trim());
        }

        return R.ok(service.getSummary(params));
    }







}