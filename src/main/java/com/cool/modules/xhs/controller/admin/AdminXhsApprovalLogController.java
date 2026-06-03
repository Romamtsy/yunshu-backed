package com.cool.modules.xhs.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R;
import com.cool.modules.policy.service.FeishuService;
import com.cool.modules.xhs.entity.XhsApprovalLogEntity;
import com.cool.modules.xhs.service.XhsApprovalLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@Tag(name = "小红书审批记录", description = "小红书审批记录")
@org.springframework.web.bind.annotation.RequestMapping("/admin/xhs/xhs/approval/log")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminXhsApprovalLogController extends BaseController<XhsApprovalLogService, XhsApprovalLogEntity> {

    @Resource
    private FeishuService feishuService;

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
    }

    @Operation(summary = "前端轮询：主动查询并同步小红书飞书状态")
    @PostMapping("/syncStatus")
    public R syncStatus(@RequestBody JSONObject params) {
        try {
            String instanceCode = params.getStr("instanceCode");
            if (cn.hutool.core.util.StrUtil.isBlank(instanceCode)) {
                return R.error("单号不能为空");
            }

            XhsApprovalLogEntity log = service.getOne(com.mybatisflex.core.query.QueryWrapper.create()
                    .eq(XhsApprovalLogEntity::getFeishuInstanceId, instanceCode));
            if (log == null) return R.error("未找到审批记录");

            if (!"PENDING".equals(log.getApprovalStatus())) {
                return R.ok(log.getApprovalStatus());
            }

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
                log.setRejectReason("approval canceled");
                service.updateById(log);
                return R.ok("CANCELED");
            }

            return R.ok("PENDING");

        } catch (Exception e) {
            // 🌟 核心拦截：捕获如 "数据入库失败" 等所有异常，返回前端展示
            return R.error(e.getMessage());
        }
    }
}
