package com.cool.modules.policy.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.PageResult;
import com.cool.core.request.R;
import com.cool.modules.policy.dto.PolicyApplyDTO;
import com.cool.modules.policy.dto.QuWeiBatchPolicyApplyDTO;
import com.cool.modules.policy.entity.PolQuWeiEntity;
import com.cool.modules.policy.service.ApprovalLogService;
import com.cool.modules.policy.service.PolQuWeiService;
import com.cool.modules.policy.service.PolicyService; // 🌟 新增：导入 PolicyService
import com.cool.modules.policy.vo.PolicyVo;
import com.mybatisflex.core.paginate.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping; // 🌟 新增：导入 GetMapping
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 政策管理_趣为
 */
@Tag(name = "政策管理_趣为", description = "政策管理_趣为")
@CoolRestController(api = {Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminPolQuWeiController extends BaseController<PolQuWeiService, PolQuWeiEntity> {

    @Resource
    private PolQuWeiService quWeiService;

    @Resource
    private ApprovalLogService approvalLogService;

    // 🌟 新增：注入你原有的 PolicyService，用于查询元数据里的广告主
    @Resource
    private PolicyService policyService;

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {}

    // ==========================================
    // 🚀 以下是改造后的审批发起接口
    // ==========================================

    @Operation(summary = "发起新增审批")
    @PostMapping("/applyAdd")
    public R applyAdd(@RequestBody PolicyApplyDTO applyDTO) {
        try {
            String instanceCode = approvalLogService.submitPolicyApproval("ADD", null, applyDTO, applyDTO.getApplyReason());
            if ("NO_APPROVAL_REQUIRED".equals(instanceCode)) {
                java.util.Map<String, Object> resp = new java.util.HashMap<>();
                resp.put("approvalNeeded", false);
                resp.put("message", "政策已由管理员直接新增成功");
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

    @Operation(summary = "发起修改审批")
    @PostMapping("/applyUpdate/{id}")
    public R applyUpdate(@PathVariable Long id, @RequestBody PolicyApplyDTO applyDTO) {
        try {
            String instanceCode = approvalLogService.submitPolicyApproval("UPDATE", id, applyDTO, applyDTO.getApplyReason());
            if ("NO_APPROVAL_REQUIRED".equals(instanceCode)) {
                java.util.Map<String, Object> resp = new java.util.HashMap<>();
                resp.put("approvalNeeded", false);
                resp.put("message", "政策审批已直接修改");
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

    @Operation(summary = "发起删除审批")
    @PostMapping("/applyDelete/{id}")
    public R applyDelete(@PathVariable Long id, @RequestBody PolicyApplyDTO applyDTO) {
        try {
            String instanceCode = approvalLogService.submitPolicyApproval("DELETE", id, null, applyDTO.getApplyReason());
            if ("NO_APPROVAL_REQUIRED".equals(instanceCode)) {
                java.util.Map<String, Object> resp = new java.util.HashMap<>();
                resp.put("approvalNeeded", false);
                resp.put("message", "政策已由管理员直接删除成功");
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

    // ==========================================
    // 🌟 新增：给前端下拉框使用的接口
    // ==========================================

    @Operation(summary = "获取广告主下拉列表")
    @GetMapping("/getAdvertiser")
    public R getAdvertiserList() {
        // 直接复用 PolicyService 里写好的逻辑
        return R.ok(policyService.getAdvertiser());
    }

    @Operation(summary = "批量政策变更审批提交")
    @PostMapping("/applyBatchUpdate")
    public R applyBatchUpdate(@RequestBody QuWeiBatchPolicyApplyDTO batchDto) {
        try {
            String instanceCode = approvalLogService.submitBatchPolicyApproval(batchDto);

            if ("NO_APPROVAL_REQUIRED".equals(instanceCode)) {
                java.util.Map<String, Object> resp = new java.util.HashMap<>();
                resp.put("approvalNeeded", false);
                resp.put("message", "政策信息已由管理员直接修改成功");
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

    @Operation(summary = "批量政策变更审批预览")
    @PostMapping("/applyBatchPreview")
    public R applyBatchPreview(@RequestBody QuWeiBatchPolicyApplyDTO batchDto) {
        try {
            return R.ok(approvalLogService.previewBatchPolicyApproval(batchDto));
        } catch (Exception e) {
            return R.error(e.getMessage());
        }
    }

    @PostMapping("/policyDataInitialization")
    @Operation(summary = "政策数据初始化", description = "从基础返点表主表补全导入趣为政策数据")
    @TokenIgnore
    public R policyDataInitialization() {
        quWeiService.policyDataInitialization();
        return R.ok();
    }

    // ==========================================
    // 📊 以下是原有的查询类接口（保持不变）
    // ==========================================

    @PostMapping("/policyPage")
    @Operation(summary = "客户政策管理 - 分页", description = "客户政策管理 - 分页")
    public R<PageResult<PolicyVo>> policyPage(@RequestAttribute() JSONObject requestParams) {
        Integer page = requestParams.getInt("page", 1);
        Integer size = requestParams.getInt("size", 20);
        if (requestParams.getBool("isExport")) size = 99999;

        Page pageResult = quWeiService.policyPage(requestParams, new Page<>(page, size));
        return R.ok(pageResult(pageResult));
    }

    @PostMapping("/policyLongTimeCreate")
    @Operation(summary = "长期政策自动创建", description = "长期政策自动创建")
    @TokenIgnore
    public R policyLongTimeCreate() {
        quWeiService.policyLongTimeCreate();
        return R.ok();
    }
}
