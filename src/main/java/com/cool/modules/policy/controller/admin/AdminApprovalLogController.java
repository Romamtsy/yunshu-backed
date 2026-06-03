package com.cool.modules.policy.controller.admin;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R; // 🌟 确保引入 R 对象
import com.cool.modules.policy.entity.ApprovalLogEntity;
import com.cool.modules.policy.service.ApprovalLogService;
import com.cool.modules.policy.service.FeishuService; // 🌟 引入飞书服务
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 审批记录表
 */
@Tag(name = "审批记录表", description = "审批记录表")
@CoolRestController(api = {Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminApprovalLogController extends BaseController<ApprovalLogService, ApprovalLogEntity> {

    @Resource
    private FeishuService feishuService;

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
    }

    @Operation(summary = "分页查询(联合查询趣为和小红书)")
    @PostMapping("/page")
    @Override
    public R page(@RequestBody JSONObject params, com.cool.core.request.CrudOption options) {
        int page = params.getInt("page", 1);
        int size = params.getInt("size", 20);
        int offset = (page - 1) * size;

        // 🌟 修正：使用 Db 工具类执行原生 SQL
        String countSql = "SELECT SUM(total) FROM (" +
                "SELECT COUNT(*) as total FROM approval_log " +
                "UNION ALL " +
                "SELECT COUNT(*) as total FROM xhs_approval_log" +
                ") t";
        
        Object totalObj = com.mybatisflex.core.row.Db.selectObject(countSql);
        long total = totalObj == null ? 0 : Long.parseLong(totalObj.toString());

        String listSql = "SELECT * FROM (" +
                "SELECT id, policy_id as policyId, operation_type as operationType, approval_status as approvalStatus, applicant_id as applicantId, apply_reason as applyReason, create_time as createTime, feishu_instance_id as feishuInstanceId FROM approval_log " +
                "UNION ALL " +
                "SELECT id, policy_id as policyId, operation_type as operationType, approval_status as approvalStatus, applicant_id as applicantId, apply_reason as applyReason, create_time as createTime, feishu_instance_id as feishuInstanceId FROM xhs_approval_log" +
                ") t ORDER BY createTime DESC LIMIT " + offset + "," + size;

        java.util.List<com.mybatisflex.core.row.Row> rows = com.mybatisflex.core.row.Db.selectListBySql(listSql);
        
        // 转换为前端需要的 List<Map>
        java.util.List<java.util.Map> list = new java.util.ArrayList<>();
        for (com.mybatisflex.core.row.Row row : rows) {
            list.add(row);
        }

        JSONObject result = new JSONObject();
        result.set("list", list);
        JSONObject pagination = new JSONObject();
        pagination.set("total", total);
        pagination.set("page", page);
        pagination.set("size", size);
        result.set("pagination", pagination);

        return R.ok(result);
    }

    @Resource
    private com.cool.modules.xhs.service.XhsApprovalLogService xhsApprovalLogService;

    // ==========================================
    // 🌟 新增：供前端定时轮询查询结果的接口
    // ==========================================
    @Operation(summary = "前端轮询：主动查询并同步飞书状态")
    @PostMapping("/syncStatus")
    public R syncStatus(@RequestBody JSONObject params) {
        try {
            String instanceCode = params.getStr("instanceCode");
            if (cn.hutool.core.util.StrUtil.isBlank(instanceCode)) {
                return R.error("单号不能为空");
            }

            // 1. 先查趣为的表
            ApprovalLogEntity log = service.getOne(com.mybatisflex.core.query.QueryWrapper.create()
                    .eq(ApprovalLogEntity::getFeishuInstanceId, instanceCode));
            
            if (log != null) {
                if (!"PENDING".equals(log.getApprovalStatus())) return R.ok(log.getApprovalStatus());
                String feishuStatus = feishuService.getApprovalInstanceStatus(instanceCode);
                if ("APPROVED".equals(feishuStatus)) {
                    service.processFeishuCallback(instanceCode, true, null);
                    return R.ok("EXECUTED");
                } else if ("REJECTED".equals(feishuStatus)) {
                    service.processFeishuCallback(instanceCode, false, "审批人驳回");
                    return R.ok("REJECTED");
                }
                if ("CANCELED".equals(feishuStatus)) {
                    log.setApprovalStatus("CANCELED");
                    log.setRejectReason("审批已撤回");
                    service.updateById(log);
                    return R.ok("CANCELED");
                }
                return R.ok("PENDING");
            }

            // 2. 如果趣为没找到，查小红书的表
            com.cool.modules.xhs.entity.XhsApprovalLogEntity xhsLog = xhsApprovalLogService.getOne(com.mybatisflex.core.query.QueryWrapper.create()
                    .eq(com.cool.modules.xhs.entity.XhsApprovalLogEntity::getFeishuInstanceId, instanceCode));

            if (xhsLog != null) {
                if (!"PENDING".equals(xhsLog.getApprovalStatus())) return R.ok(xhsLog.getApprovalStatus());
                String feishuStatus = feishuService.getApprovalInstanceStatus(instanceCode);
                if ("APPROVED".equals(feishuStatus)) {
                    xhsApprovalLogService.processFeishuCallback(instanceCode, true, null);
                    return R.ok("EXECUTED");
                } else if ("REJECTED".equals(feishuStatus)) {
                    xhsApprovalLogService.processFeishuCallback(instanceCode, false, "审批人驳回");
                    return R.ok("REJECTED");
                }
                if ("CANCELED".equals(feishuStatus)) {
                    xhsLog.setApprovalStatus("CANCELED");
                    xhsLog.setRejectReason("审批已撤回");
                    xhsApprovalLogService.updateById(xhsLog);
                    return R.ok("CANCELED");
                }
                return R.ok("PENDING");
            }

            return R.error("未找到审批记录");

        } catch (Exception e) {
            return R.error(e.getMessage());
        }
    }

    // ==========================================
    // (可选保留) 之前的 Webhook 接口，如果你不用外网穿透，这段代码其实可以删掉
    // ==========================================
    @Operation(summary = "飞书审批回调", description = "接收飞书审批结果，自动更新数据")
    @PostMapping("/feishu/callback")
    @TokenIgnore
    public Object feishuCallback(@RequestBody JSONObject feishuData) {
        if (feishuData.containsKey("challenge")) {
            JSONObject challengeRes = new JSONObject();
            challengeRes.set("challenge", feishuData.getStr("challenge"));
            return challengeRes;
        }

        JSONObject header = feishuData.getJSONObject("header");
        if (header != null && "approval_instance".equals(header.getStr("event_type"))) {
            JSONObject event = feishuData.getJSONObject("event");
            String instanceCode = event.getStr("instance_code");
            String status = event.getStr("status");

            if ("APPROVED".equals(status)) {
                service.processFeishuCallback(instanceCode, true, null);
            } else if ("REJECTED".equals(status)) {
                service.processFeishuCallback(instanceCode, false, "审批人已驳回");
            } else if ("CANCELED".equals(status)) {
                ApprovalLogEntity log = service.getOne(com.mybatisflex.core.query.QueryWrapper.create()
                        .eq(ApprovalLogEntity::getFeishuInstanceId, instanceCode));
                if (log != null && "PENDING".equals(log.getApprovalStatus())) {
                    log.setApprovalStatus("CANCELED");
                    log.setRejectReason("审批已撤回");
                    service.updateById(log);
                } else {
                    com.cool.modules.xhs.entity.XhsApprovalLogEntity xhsLog =
                            xhsApprovalLogService.getOne(com.mybatisflex.core.query.QueryWrapper.create()
                                    .eq(com.cool.modules.xhs.entity.XhsApprovalLogEntity::getFeishuInstanceId,
                                            instanceCode));
                    if (xhsLog != null && "PENDING".equals(xhsLog.getApprovalStatus())) {
                        xhsLog.setApprovalStatus("CANCELED");
                        xhsLog.setRejectReason("审批已撤回");
                        xhsApprovalLogService.updateById(xhsLog);
                    }
                }
            }
        }
        return JSONUtil.createObj().set("msg", "success");
    }
}
