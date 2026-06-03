package com.cool.modules.xhs.controller.admin;

import cn.hutool.json.JSONObject;   // ← 必须用 hutool 的！
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.xhs.entity.PoliceEntity;
import com.cool.modules.xhs.service.PoliceService;
import com.cool.modules.xhs.service.TuAmountService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import com.cool.modules.xhs.service.profitService;

import org.springframework.scheduling.annotation.Async;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import com.cool.core.annotation.TokenIgnore;
import com.cool.modules.xhs.dto.XhsPolicyApplyDTO;
import com.cool.modules.xhs.dto.XhsBatchPolicyApplyDTO;
import com.cool.modules.xhs.service.XhsApprovalLogService;
import java.util.List;
import java.util.Map;
import io.swagger.v3.oas.annotations.Operation;
import com.cool.core.request.R;
import org.springframework.web.bind.annotation.RequestAttribute;

@Tag(name = "小红书-政策管理", description = "小红书-政策管理")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminPoliceController extends BaseController<PoliceService, PoliceEntity> {

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

        var qw = com.mybatisflex.core.query.QueryWrapper.create();

        // ===============================
        // 精确匹配（下拉框字段）
        // ===============================

        String subAccountId = requestParams.getStr("subAccountId");
        if (subAccountId != null && !subAccountId.isEmpty()) {
            qw.eq("sub_account_id", subAccountId);
        }

        String customerType = requestParams.getStr("customerType");
        if (customerType != null && !customerType.isEmpty()) {
            qw.eq("customer_type", customerType);
        }

        String customerShortName = requestParams.getStr("customerShortName");
        if (customerShortName != null && !customerShortName.isEmpty()) {
            qw.eq("customer_short_name", customerShortName);
        }

        // ===============================
        // 模糊匹配
        // ===============================

        String subAccountName = requestParams.getStr("subAccountName");
        if (subAccountName != null && !subAccountName.isEmpty()) {
            qw.like("sub_account_name", subAccountName);
        }

        String customer = requestParams.getStr("customer");
        if (customer != null && !customer.isEmpty()) {
            qw.like("customer", customer);
        }

        String remark = requestParams.getStr("remark");
        if (remark != null && !remark.isEmpty()) {
            qw.like("remark", remark);
        }

        // ===============================
        // 数值范围（默认返点）
        // ===============================

        var defaultRebateMin = requestParams.getBigDecimal("defaultRebateMin");
        var defaultRebateMax = requestParams.getBigDecimal("defaultRebateMax");
        if (defaultRebateMin != null) qw.ge("default_rebate", defaultRebateMin);
        if (defaultRebateMax != null) qw.le("default_rebate", defaultRebateMax);

        // ===============================
        // 日期范围
        // ===============================

        String startDate = requestParams.getStr("openDateStart");
        String endDate = requestParams.getStr("openDateEnd");

        if (startDate != null && !startDate.isEmpty()) {
            qw.ge("open_date", startDate);
        }
        if (endDate != null && !endDate.isEmpty()) {
            qw.le("open_date", endDate + " 23:59:59");
        }

        // ===============================
        // 排序（最新更新时间）
        // ===============================

        qw.orderBy("update_time", false);

        // ===============================
        // CoolAdmin 分页适配
        // ===============================
        setPageOption(
                createOp()
                        .queryWrapper(qw)
        );
    }


    @jakarta.annotation.Resource
    private AdminUserController adminUserController;

    @jakarta.annotation.Resource
    private XhsApprovalLogService xhsApprovalLogService;

    // ==========================================
    // 🚀 以下是统一 CRUD 的覆盖实现
    // ==========================================

    @Override
    protected R update(@RequestBody PoliceEntity entity, @RequestAttribute() JSONObject requestParams) {
        try {
            XhsPolicyApplyDTO applyDTO = cn.hutool.json.JSONUtil.toBean(cn.hutool.json.JSONUtil.toJsonStr(requestParams), XhsPolicyApplyDTO.class);
            String instanceCode = xhsApprovalLogService.submitPolicyApproval("UPDATE", entity.getId(), applyDTO, applyDTO.getApplyReason());

            // 因为 Service 里面直接返回了 NO_APPROVAL_REQUIRED，这里会直接走这个分支返回给前端
            if ("NO_APPROVAL_REQUIRED".equals(instanceCode)) {
                java.util.Map<String, Object> resp = new java.util.HashMap<>();
                resp.put("approvalNeeded", false);
                resp.put("message", "政策信息已直接修改成功");
                return R.ok(resp);
            }
            java.util.Map<String, Object> resp = new java.util.HashMap<>();
            resp.put("approvalNeeded", true);
            resp.put("instanceCode", instanceCode);
            return R.ok(resp);
        } catch (Exception e) {
            return R.error(e.getMessage());
        }
    }

    @Operation(summary = "删除")
    @PostMapping("/delete")
    @Override
    protected R delete(HttpServletRequest request, @RequestBody Map<String, Object> params,
        @RequestAttribute() JSONObject requestParams) {
        return super.delete(request, params, requestParams);
    }

    @jakarta.annotation.Resource
    private AdminNowDoubleSelfController adminNowDoubleSelfController;

    @jakarta.annotation.Resource
    private AdminSelfController adminSelfController;

    @jakarta.annotation.Resource
    private AdminManagementController adminManagementController;

    @jakarta.annotation.Resource
    private AdminBimonthBaseController adminBimonthBaseController;

    @jakarta.annotation.Resource
    private TuAmountService tuAmountService;

    @jakarta.annotation.Resource
    private org.springframework.context.ApplicationContext applicationContext;

    @jakarta.annotation.Resource
    private profitService profitService;



    @Async
    public void delaySettle() {
        try {
            var log = org.slf4j.LoggerFactory.getLogger(getClass());

            // 1️⃣ 先等吐点前置任务完成（你已经在 syncAt8 里调了）
            log.info("【8点任务】吐点结算将在10分钟后执行...");
            Thread.sleep(10 * 60 * 1000L);

            // 2️⃣ 吐点全量结算
            log.info("【8点任务】开始执行吐点全量结算 settleAll");
            tuAmountService.settleAll();
            log.info("【8点任务】吐点全量结算完成");

            // 3️⃣ 再等 10 分钟（关键）
            log.info("【8点任务】等待吐点数据稳定，10分钟后开始重算利润表...");
            Thread.sleep(10 * 60 * 1000L);

            // 4️⃣ 重算双月利润表
            log.info("【8点任务】开始重算双月利润表 buildProfit");
            profitService.buildProfit();
            log.info("【8点任务】双月利润表重算完成");

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            org.slf4j.LoggerFactory.getLogger(getClass())
                    .warn("【8点任务】延迟任务被中断", e);
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(getClass())
                    .error("【8点任务】吐点/利润表任务执行失败", e);
        }
    }






    @PostMapping("/init")
    @Operation(summary = "初始化小红书政策表")
    @TokenIgnore
    public R initPolicy(@RequestBody List<com.alibaba.fastjson2.JSONObject> dataList) {

        service.initPolicyFromExcel(dataList);

        return R.ok("政策初始化完成");
    }

    @PostMapping("/" +
            "" +
            "")
    @TokenIgnore
    @Operation(summary = "七点任务：客户信息 + 乘风昨日 + 聚光昨日")
    public Object syncAt7() {
        // 0. 每月补齐返点政策
        service.autoExtendPolicy();

        // 1. 用户管理表同步
        adminManagementController.sync();

        // 2. 客户信息表同步
        adminUserController.sync();

        // 3. 乘风昨日同步
        adminSelfController.syncChengfengYesterday();

        // 4. 聚光昨日同步
        adminSelfController.syncJuguangYesterday();

        // 5. 开户时间同步
        service.syncOpenDate();

        cn.hutool.json.JSONObject resp = new cn.hutool.json.JSONObject();
        resp.set("message", "七点任务执行完成：用户管理+客户信息+乘风昨日+聚光昨日+每月补齐返点政策");
        return resp;
    }


    @PostMapping("/syncOpenDate")
    @TokenIgnore
    @Operation(summary = "开户时间同步")
    public void syncOpenDate() {

        // 5. 开户时间同步
        service.syncOpenDate();

    }


    @PostMapping("/syncAt8")
    @TokenIgnore
    @Operation(summary = "八点任务：双月自运营率同步")
    public Object syncAt8() {

        // 1. 双月自运营率同步
        adminNowDoubleSelfController.sync();

        // 2. 双月基础表更新同步
        adminBimonthBaseController.generateAll();

        // 3. 双月吐点表更新同步（通过代理调用 @Async）
        applicationContext
                .getBean(AdminPoliceController.class)
                .delaySettle();


        cn.hutool.json.JSONObject resp = new cn.hutool.json.JSONObject();
        resp.set("message", "八点任务执行完成：双月自运营率同步+双月基础数据处理");
        return resp;
    }



    @PostMapping("/syncPayCompanyByCustomer")
    @TokenIgnore
    @Operation(summary = "根据客户简称同步政策表打款方")
    public R syncPayCompanyByCustomer() {

        service.syncPayCompanyByCustomerShortName();

        return R.ok("打款方同步完成（customerShortName → fin_pay_group）");
    }



    @PostMapping("/batchUpdate")
    @Operation(summary = "批量政策变更审批提交")
    public R batchUpdate(@RequestBody XhsBatchPolicyApplyDTO batchDto) {
        try {
            String instanceCode = xhsApprovalLogService.submitBatchPolicyApproval(batchDto);

            if ("NO_APPROVAL_REQUIRED".equals(instanceCode)) {
                java.util.Map<String, Object> resp = new java.util.HashMap<>();
                resp.put("approvalNeeded", false);
                resp.put("message", "政策信息已直接修改成功");
                return R.ok(resp);
            }
            java.util.Map<String, Object> resp = new java.util.HashMap<>();
            resp.put("approvalNeeded", true);
            resp.put("instanceCode", instanceCode);
            return R.ok(resp);
        } catch (Exception e) {
            return R.error(e.getMessage());
        }
    }

    @PostMapping("/batchPreview")
    @Operation(summary = "批量政策变更审批预览")
    public R batchPreview(@RequestBody XhsBatchPolicyApplyDTO batchDto) {
        try {
            return R.ok(xhsApprovalLogService.previewBatchPolicyApproval(batchDto));
        } catch (Exception e) {
            return R.error(e.getMessage());
        }
    }


}
