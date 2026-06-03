package com.cool.modules.xhs.service.impl;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.util.CoolSecurityUtil;
import com.cool.modules.base.entity.sys.BaseSysUserEntity;
import com.cool.modules.base.mapper.sys.BaseSysUserMapper;
import com.cool.modules.policy.service.FeishuService;
import com.cool.modules.policy.vo.BatchPolicyDiffPreviewVO;
import com.cool.modules.xhs.dto.XhsBatchPolicyApplyDTO;
import com.cool.modules.xhs.entity.PoliceEntity;
import com.cool.modules.xhs.entity.XhsApprovalLogEntity;
import com.cool.modules.xhs.mapper.PoliceMapper;
import com.cool.modules.xhs.mapper.XhsApprovalLogMapper;
import com.cool.modules.xhs.service.XhsApprovalLogService;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import jakarta.annotation.Resource;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
public class XhsApprovalLogServiceImpl extends BaseServiceImpl<XhsApprovalLogMapper, XhsApprovalLogEntity>
        implements XhsApprovalLogService {

    private static final String XHS_APPROVAL_CODE = "70C47695-2876-49EF-9890-1CA0776EBD4D";
    private static final String XHS_APPROVAL_TEXT_WIDGET_ID = "widget17786375498140001";
    private static final String XHS_APPLY_REASON_WIDGET_ID = "widget17793500200810001";
    private static final String XHS_DETAIL_WIDGET_ID = "widget17793451861540001";
    private static final String XHS_DETAIL_CHANGE_TYPE_WIDGET_ID = "widget17793454707720001";
    private static final String XHS_DETAIL_CUSTOMER_NAME_WIDGET_ID = "widget17793457315780001";
    private static final String XHS_DETAIL_SUB_ACCOUNT_ID_WIDGET_ID = "widget17793457622660001";
    private static final String XHS_DETAIL_CHANGE_CONTENT_WIDGET_ID = "widget17793457850820001";
    private static final String XHS_DETAIL_OLD_VALUE_WIDGET_ID = "widget17793457948890001";
    private static final String XHS_DETAIL_NEW_VALUE_WIDGET_ID = "widget17793458044330001";
    private static final boolean BLOCK_PARALLEL_APPROVAL = false;

    @Resource
    private PoliceMapper policeMapper;

    @Resource
    private FeishuService feishuService;

    @Resource
    private BaseSysUserMapper baseSysUserMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String submitPolicyApproval(String operationType, Long policyId, PoliceEntity newData,
            String applyReason) {

        // 获取当前登录用户
        Long currentUserId = CoolSecurityUtil.getCurrentUserId();
        BaseSysUserEntity currentUser = baseSysUserMapper.selectOneById(currentUserId);
        boolean isAdmin = currentUser != null && "admin".equals(currentUser.getUsername());

        // 🔑 Admin 特权通道：所有操作(ADD/UPDATE/DELETE)直接落库
        if (isAdmin) {
            switch (operationType) {
                case "ADD":
                    newData.setId(null);
                    policeMapper.insert(newData);
                    break;
                case "UPDATE":
                    if (policyId != null) {
                        newData.setId(policyId);
                        policeMapper.update(newData);
                    }
                    break;
                case "DELETE":
                    if (policyId != null) {
                        policeMapper.deleteById(policyId);
                    }
                    break;
            }
            return "NO_APPROVAL_REQUIRED";
        }

        // 🌟 拦截非授权发起人（admin 已在上方直通，此处只校验普通用户）
        if (currentUser != null) {
            String name = currentUser.getName();
            List<String> allowedNames = java.util.Arrays.asList("宋莉莉", "陈韩", "周卓丽");
            if (name == null || !allowedNames.contains(name)) {
                throw new com.cool.core.exception.CoolException("您没有发起政策审批的权限！仅限宋莉莉、陈韩、周卓丽等指定人员发起。");
            }
        }

        // ==========================================
        // 🚀 核心校验：针对"新增 (ADD)" (使用子账户 ID 查重)
        // ==========================================
        if ("ADD".equals(operationType)) {
            String subAccountId = newData.getSubAccountId();

            if (cn.hutool.core.util.StrUtil.isBlank(subAccountId)) {
                throw new RuntimeException("子账户ID不能为空！");
            }

            // 🌟 校验 1：业务表防重（子账户ID）
            long existCount = policeMapper.selectCountByQuery(QueryWrapper.create()
                    .eq(PoliceEntity::getSubAccountId, subAccountId));
            if (existCount > 0) {
                throw new RuntimeException("校验失败：该子账户ID已存在，无法重复新增！");
            }

            // 🌟 校验 2：审批表防并发（子账户ID）
            long pendingCount = this.count(QueryWrapper.create()
                    .eq(XhsApprovalLogEntity::getOperationType, "ADD")
                    .eq(XhsApprovalLogEntity::getApprovalStatus, "PENDING")
                    .like(XhsApprovalLogEntity::getAfterContent, "\"subAccountId\":\"" + subAccountId + "\""));
            if (BLOCK_PARALLEL_APPROVAL && pendingCount > 0) {
                throw new RuntimeException("校验失败：该子账户ID的新增申请正在飞书审批中，请勿重复提交！");
            }
        }

        // 对于 UPDATE 操作：先判断是否需要发起审批（仅当返点或垫付款发生变更时才需要）
        if ("UPDATE".equals(operationType) && policyId != null) {
            PoliceEntity oldData = policeMapper.selectOneById(policyId);
            if (oldData == null) {
                throw new RuntimeException("未找到要修改的政策记录: " + policyId);
            }

            boolean rebateChanged = false;
            boolean advanceChanged = false;

            // 比较默认返点
            if (oldData.getDefaultRebate() == null) {
                rebateChanged = newData.getDefaultRebate() != null;
            } else {
                rebateChanged = !oldData.getDefaultRebate().equals(newData.getDefaultRebate());
            }

            // 比较单月/双月返点（JSON 列表），使用 equals 比较即可
            if (!rebateChanged) {
                if (oldData.getMonthRebate() == null) {
                    rebateChanged = newData.getMonthRebate() != null && !newData.getMonthRebate().isEmpty();
                } else {
                    rebateChanged = !oldData.getMonthRebate().equals(newData.getMonthRebate());
                }
            }
            if (!rebateChanged) {
                if (oldData.getBiMonthRebate() == null) {
                    rebateChanged = newData.getBiMonthRebate() != null && !newData.getBiMonthRebate().isEmpty();
                } else {
                    rebateChanged = !oldData.getBiMonthRebate().equals(newData.getBiMonthRebate());
                }
            }

            // 比较垫付款
            if (oldData.getAdvancePayment() == null) {
                advanceChanged = newData.getAdvancePayment() != null && !newData.getAdvancePayment().isEmpty();
            } else {
                advanceChanged = !oldData.getAdvancePayment().equals(newData.getAdvancePayment());
            }

            boolean basicChanged = hasXhsBasicFieldChanged(oldData, newData);
            boolean approvalNeeded = basicChanged || rebateChanged || advanceChanged;

            if (!approvalNeeded) {
                // 不需要走飞书审批：直接更新数据库并返回特殊标识
                newData.setId(policyId);
                policeMapper.update(newData);
                return "NO_APPROVAL_REQUIRED";
            }

            // 只有在需要审批的情况下再进行并发校验和后续审批流程
            long pendingCount = this.count(QueryWrapper.create()
                    .eq(XhsApprovalLogEntity::getPolicyId, policyId)
                    .eq(XhsApprovalLogEntity::getApprovalStatus, "PENDING"));
            if (BLOCK_PARALLEL_APPROVAL && pendingCount > 0) {
                throw new RuntimeException("该政策正在审批中，请等待审批结果后再操作！");
            }

            // 需要审批时，申请理由必须填写
            if (cn.hutool.core.util.StrUtil.isBlank(applyReason)) {
                throw new RuntimeException("修改政策内容需填写申请理由");
            }
        } else if (!"ADD".equals(operationType) && policyId != null) {
            // 其他非新增且未走上面 UPDATE 分支的情况（例如 DELETE），保留并发校验
            long pendingCount = this.count(QueryWrapper.create()
                    .eq(XhsApprovalLogEntity::getPolicyId, policyId)
                    .eq(XhsApprovalLogEntity::getApprovalStatus, "PENDING"));
            if (BLOCK_PARALLEL_APPROVAL && pendingCount > 0) {
                throw new RuntimeException("该政策正在审批中，请等待审批结果后再操作！");
            }
        }

        String feishuUserId = null;
        if (currentUser != null) {
            System.out.println("\n====== [小红书审批流程] 准备发起飞书审批 ======");
            System.out.println("👉 当前登录系统账号 username: " + currentUser.getUsername());
            feishuUserId = currentUser.getFeiShuUserId();
            System.out.println("👉 数据库查询到关联的 feishuid: " + feishuUserId);
        }

        if (cn.hutool.core.util.StrUtil.isBlank(feishuUserId)) {
            throw new RuntimeException("当前登录账号未绑定飞书ID，无法发起审批！");
        }

        System.out.println("🚀 最终决定以 feishuid=" + feishuUserId + " 的身份发起小红书送审请求！");
        System.out.println("============================================\n");

        // 组装审批记录实体
        XhsApprovalLogEntity approvalLog = new XhsApprovalLogEntity();
        approvalLog.setOperationType(operationType);
        approvalLog.setPolicyId(policyId);
        approvalLog.setApprovalStatus("PENDING");
        approvalLog.setApplyReason(applyReason);
        approvalLog.setApplicantId(currentUserId);

        if (!"ADD".equals(operationType) && policyId != null) {
            PoliceEntity oldData = policeMapper.selectOneById(policyId);
            approvalLog.setBeforeContent(oldData);
        }

        if (!"DELETE".equals(operationType)) {
            approvalLog.setAfterContent(newData);
        }

        this.save(approvalLog);

        JSONArray detailRows = new JSONArray();
        addXhsApprovalDetailRows(detailRows, operationType, approvalLog.getBeforeContent(),
                approvalLog.getAfterContent());

        // 提交飞书审批，使用小红书专用审批码和明细表结构
        String instanceCode = feishuService.createApprovalInstance(
                feishuUserId, XHS_APPROVAL_CODE, buildXhsBatchApprovalForm(applyReason, detailRows));

        approvalLog.setFeishuInstanceId(instanceCode);
        this.updateById(approvalLog);

        return instanceCode;
    }

    @Override
    public BatchPolicyDiffPreviewVO previewBatchPolicyApproval(XhsBatchPolicyApplyDTO batchDto) {
        validateXhsPreviewBatch(batchDto);
        return buildXhsBatchDiffPreview(batchDto);
    }

    // ==========================================
    // 🚀 批量审批提交（购物车模式 - 支持 ADD/UPDATE/DELETE 混合）
    // ==========================================
    @Override
    @Transactional(rollbackFor = Exception.class)
    public String submitBatchPolicyApproval(XhsBatchPolicyApplyDTO batchDto) {

        // 1. 参数校验
        if (batchDto == null || batchDto.getItems() == null || batchDto.getItems().isEmpty()) {
            throw new RuntimeException("批量操作列表不能为空！");
        }
        if (batchDto.getItems().size() > 30) {
            throw new RuntimeException("单次批量提交最多支持 30 条操作记录！");
        }

        // 2. 获取当前用户 & 判断身份
        Long currentUserId = CoolSecurityUtil.getCurrentUserId();
        BaseSysUserEntity currentUser = baseSysUserMapper.selectOneById(currentUserId);
        boolean isAdmin = currentUser != null && "admin".equals(currentUser.getUsername());

        // 🔑 Admin 特权通道：直接批量执行所有操作（增/删/改），不走飞书审批
        if (isAdmin) {
            for (XhsBatchPolicyApplyDTO.BatchItem item : batchDto.getItems()) {
                PoliceEntity data = item.getData();
                switch (item.getOperationType()) {
                    case "ADD":
                        data.setId(null);
                        policeMapper.insert(data);
                        break;
                    case "UPDATE":
                        if (data.getId() == null) {
                            throw new RuntimeException("修改操作缺少 ID（policyId）！");
                        }
                        policeMapper.update(data);
                        break;
                    case "DELETE":
                        if (data.getId() == null) {
                            throw new RuntimeException("删除操作缺少 ID（policyId）！");
                        }
                        policeMapper.deleteById(data.getId());
                        break;
                    default:
                        throw new RuntimeException("不支持的操作类型: " + item.getOperationType());
                }
            }
            System.out.println("🔑 [Admin特权] 直接批量执行 " + batchDto.getItems().size() + " 条小红书政策操作");
            return "NO_APPROVAL_REQUIRED";
        }

        // 3. 普通用户权限校验
        if (currentUser != null) {
            String name = currentUser.getName();
            List<String> allowedNames = java.util.Arrays.asList("宋莉莉", "陈韩", "周卓丽");
            if (name == null || !allowedNames.contains(name)) {
                throw new com.cool.core.exception.CoolException("您没有发起政策审批的权限！仅限宋莉莉、陈韩、周卓丽等指定人员发起。");
            }
        }

        // 4. 普通用户必须填写申请理由
        if (cn.hutool.core.util.StrUtil.isBlank(batchDto.getApplyReason())) {
            throw new RuntimeException("批量审批必须填写申请理由！");
        }

        // 5. 解析飞书用户ID
        String feishuUserId = null;
        if (currentUser != null) {
            feishuUserId = currentUser.getFeiShuUserId();
        }
        if (cn.hutool.core.util.StrUtil.isBlank(feishuUserId)) {
            throw new RuntimeException("当前登录账号未绑定飞书ID，无法发起审批！");
        }

        // 6. 遍历操作列表，为每项生成审批日志
        List<XhsApprovalLogEntity> logList = new ArrayList<>();
        StringBuilder contentBuilder = new StringBuilder();
        contentBuilder.append("【小红书-政策批量审批】\n");
        contentBuilder.append("申请理由：").append(batchDto.getApplyReason()).append("\n");
        contentBuilder.append("操作数量：").append(batchDto.getItems().size()).append(" 条\n");
        contentBuilder.append("---\n");
        JSONArray detailRows = new JSONArray();

        int index = 0;
        for (XhsBatchPolicyApplyDTO.BatchItem item : batchDto.getItems()) {
            index++;
            String opType = item.getOperationType();
            PoliceEntity data = item.getData();
            Long policyId = data != null ? data.getId() : null;

            // 并发校验（UPDATE/DELETE 需要）
            if (("UPDATE".equals(opType) || "DELETE".equals(opType)) && policyId != null) {
                long pendingCount = this.count(QueryWrapper.create()
                        .eq(XhsApprovalLogEntity::getPolicyId, policyId)
                        .eq(XhsApprovalLogEntity::getApprovalStatus, "PENDING"));
                if (BLOCK_PARALLEL_APPROVAL && pendingCount > 0) {
                    throw new RuntimeException("第 " + index + " 条：政策 ID=" + policyId + " 正在审批中，请等待后再操作！");
                }
            }

            // 构建审批日志
            XhsApprovalLogEntity approvalLog = new XhsApprovalLogEntity();
            approvalLog.setOperationType(opType);
            approvalLog.setPolicyId(policyId);
            approvalLog.setApprovalStatus("PENDING");
            approvalLog.setApplyReason(batchDto.getApplyReason());
            approvalLog.setApplicantId(currentUserId);

            // 根据操作类型填充 before/after 内容
            String accountName = "未知";
            String accountId = "未知";
            switch (opType) {
                case "ADD":
                    approvalLog.setAfterContent(data);
                    accountName = data.getSubAccountName() != null ? data.getSubAccountName() : "新客户";
                    accountId = data.getSubAccountId() != null ? data.getSubAccountId() : "待分配";
                    break;
                case "UPDATE":
                    if (policyId == null) {
                        throw new RuntimeException("第 " + index + " 条修改操作缺少 ID！");
                    }
                    PoliceEntity oldData = policeMapper.selectOneById(policyId);
                    if (oldData == null) {
                        throw new RuntimeException("第 " + index + " 条：未找到政策记录 ID=" + policyId);
                    }
                    approvalLog.setBeforeContent(oldData);
                    approvalLog.setAfterContent(data);
                    accountName = oldData.getSubAccountName() != null ? oldData.getSubAccountName() : "未知";
                    accountId = oldData.getSubAccountId() != null ? oldData.getSubAccountId() : "未知";
                    break;
                case "DELETE":
                    if (policyId == null) {
                        throw new RuntimeException("第 " + index + " 条删除操作缺少 ID！");
                    }
                    PoliceEntity delData = policeMapper.selectOneById(policyId);
                    if (delData == null) {
                        throw new RuntimeException("第 " + index + " 条：未找到要删除的政策记录 ID=" + policyId);
                    }
                    approvalLog.setBeforeContent(delData);
                    accountName = delData.getSubAccountName() != null ? delData.getSubAccountName() : "未知";
                    accountId = delData.getSubAccountId() != null ? delData.getSubAccountId() : "未知";
                    break;
                default:
                    throw new RuntimeException("第 " + index + " 条：不支持的操作类型 " + opType);
            }

            this.save(approvalLog);
            logList.add(approvalLog);

            // 针对 ADD, DELETE, UPDATE 动态生成高可读性的明细文本，直观展示资金字段变更差异
            switch (opType) {
                case "ADD":
                    contentBuilder.append(index).append(". 【新增】客户: ").append(accountName).append(" (ID:").append(accountId).append(")\n");
                    contentBuilder.append("  - 默认返点: ").append(data.getDefaultRebate() != null ? data.getDefaultRebate() : "无").append("\n");
                    contentBuilder.append("  - 单月返点: ").append(formatXhsRebates(data.getMonthRebate())).append("\n");
                    contentBuilder.append("  - 双月返点: ").append(formatXhsRebates(data.getBiMonthRebate())).append("\n");
                    contentBuilder.append("  - 垫付款: ").append(formatXhsAdvance(data.getAdvancePayment())).append("\n");
                    addXhsDetailRow(detailRows, "新增", accountName, accountId, "默认返点", "无",
                            data.getDefaultRebate() != null ? String.valueOf(data.getDefaultRebate()) : "无");
                    addXhsDetailRow(detailRows, "新增", accountName, accountId, "单月返点", "无",
                            formatXhsRebatesForFeishu(data.getMonthRebate()));
                    addXhsDetailRow(detailRows, "新增", accountName, accountId, "双月返点", "无",
                            formatXhsRebatesForFeishu(data.getBiMonthRebate()));
                    addXhsDetailRow(detailRows, "新增", accountName, accountId, "垫付款", "无",
                            formatXhsAdvanceForFeishu(data.getAdvancePayment()));
                    break;
                case "DELETE":
                    contentBuilder.append(index).append(". 【删除】客户: ").append(accountName).append(" (ID:").append(accountId).append(")\n");
                    addXhsDetailRow(detailRows, "删除", accountName, accountId, "政策内容", "当前政策将被删除", "无");
                    break;
                case "UPDATE":
                    contentBuilder.append(index).append(". 【修改】客户: ").append(accountName).append(" (ID:").append(accountId).append(")\n");
                    PoliceEntity oldData = approvalLog.getBeforeContent();
                    addXhsBasicFieldRows(detailRows, accountName, accountId, oldData, data);
                    
                    // 默认返点对比
                    Double oldDef = oldData.getDefaultRebate();
                    Double newDef = data.getDefaultRebate();
                    boolean defaultRebateChanged = false;
                    if (oldDef == null) {
                        defaultRebateChanged = (newDef != null);
                    } else {
                        defaultRebateChanged = !oldDef.equals(newDef);
                    }
                    if (defaultRebateChanged) {
                        contentBuilder.append("  - 默认返点: ")
                                .append(oldDef != null ? oldDef : "无")
                                .append(" -> ")
                                .append(newDef != null ? newDef : "无")
                                .append("\n");
                        addXhsDetailRow(detailRows, "修改", accountName, accountId, "默认返点",
                                oldDef != null ? String.valueOf(oldDef) : "无",
                                newDef != null ? String.valueOf(newDef) : "无");
                    }

                    // 单月返点对比
                    String oldMonthStr = formatXhsRebates(oldData.getMonthRebate());
                    String newMonthStr = formatXhsRebates(data.getMonthRebate());
                    if (!oldMonthStr.equals(newMonthStr)) {
                        contentBuilder.append("  - 单月返点: ")
                                .append(oldMonthStr)
                                .append(" -> ")
                                .append(newMonthStr)
                                .append("\n");
                        addXhsDetailRow(detailRows, "修改", accountName, accountId, "单月返点",
                                formatChangedXhsRebatesForFeishu(oldData.getMonthRebate(), data.getMonthRebate(), true),
                                formatChangedXhsRebatesForFeishu(oldData.getMonthRebate(), data.getMonthRebate(), false));
                    }

                    // 双月返点对比
                    String oldBiMonthStr = formatXhsRebates(oldData.getBiMonthRebate());
                    String newBiMonthStr = formatXhsRebates(data.getBiMonthRebate());
                    if (!oldBiMonthStr.equals(newBiMonthStr)) {
                        contentBuilder.append("  - 双月返点: ")
                                .append(oldBiMonthStr)
                                .append(" -> ")
                                .append(newBiMonthStr)
                                .append("\n");
                        addXhsDetailRow(detailRows, "修改", accountName, accountId, "双月返点",
                                formatChangedXhsRebatesForFeishu(oldData.getBiMonthRebate(), data.getBiMonthRebate(), true),
                                formatChangedXhsRebatesForFeishu(oldData.getBiMonthRebate(), data.getBiMonthRebate(), false));
                    }

                    // 垫付款对比
                    String oldAdvanceStr = formatXhsAdvance(oldData.getAdvancePayment());
                    String newAdvanceStr = formatXhsAdvance(data.getAdvancePayment());
                    if (!oldAdvanceStr.equals(newAdvanceStr)) {
                        contentBuilder.append("  - 垫付款: ")
                                .append(oldAdvanceStr)
                                .append(" -> ")
                                .append(newAdvanceStr)
                                .append("\n");
                        addXhsDetailRow(detailRows, "修改", accountName, accountId, "垫付款",
                                formatChangedXhsAdvanceForFeishu(oldData.getAdvancePayment(), data.getAdvancePayment(), true),
                                formatChangedXhsAdvanceForFeishu(oldData.getAdvancePayment(), data.getAdvancePayment(), false));
                    }
                    break;
            }
        }

        // 7. 调用飞书创建审批实例
        String instanceCode = feishuService.createApprovalInstance(
                feishuUserId, XHS_APPROVAL_CODE, buildXhsBatchApprovalForm(batchDto.getApplyReason(), detailRows));

        // 8. 回填 feishuInstanceId
        for (XhsApprovalLogEntity log : logList) {
            log.setFeishuInstanceId(instanceCode);
            this.updateById(log);
        }

        System.out.println("🚀 [小红书批量审批] 已提交 " + logList.size() + " 条操作，飞书实例: " + instanceCode);

        return instanceCode;
    }

    // ==========================================
    // 🔄 飞书回调处理（批量兼容 + 全操作类型支持）
    // ==========================================
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void processFeishuCallback(String instanceCode, boolean isApproved, String rejectReason) {
        List<XhsApprovalLogEntity> approvalLogs = this.list(QueryWrapper.create()
                .eq(XhsApprovalLogEntity::getFeishuInstanceId, instanceCode));

        if (approvalLogs == null || approvalLogs.isEmpty()) {
            throw new RuntimeException("未找到对应的审批记录：" + instanceCode);
        }

        for (XhsApprovalLogEntity approvalLog : approvalLogs) {
            if (!"PENDING".equals(approvalLog.getApprovalStatus())) {
                continue;
            }

            if (!isApproved) {
                approvalLog.setApprovalStatus("REJECTED");
                approvalLog.setRejectReason(rejectReason);
                this.updateById(approvalLog);
                continue;
            }

            String opType = approvalLog.getOperationType();
            PoliceEntity afterData = approvalLog.getAfterContent();

            try {
                switch (opType) {
                    case "ADD":
                        afterData.setId(null);
                        policeMapper.insert(afterData);
                        break;
                    case "UPDATE":
                        afterData.setId(approvalLog.getPolicyId());
                        policeMapper.update(afterData);
                        break;
                    case "DELETE":
                        policeMapper.deleteById(approvalLog.getPolicyId());
                        break;
                }
                approvalLog.setApprovalStatus("EXECUTED");
            } catch (Exception e) {
                approvalLog.setApprovalStatus("FAILED");
                this.updateById(approvalLog);
                throw new RuntimeException("审批通过，但数据入库失败（policyId=" + approvalLog.getPolicyId() + "）：" + e.getMessage());
            }

            this.updateById(approvalLog);
        }
    }

    private JSONArray buildXhsBatchApprovalForm(String applyReason, JSONArray detailRows) {
        JSONArray formValues = new JSONArray();

        JSONObject reasonItem = new JSONObject();
        reasonItem.set("id", XHS_APPLY_REASON_WIDGET_ID);
        reasonItem.set("type", "textarea");
        reasonItem.set("value", applyReason == null ? "" : applyReason);
        formValues.add(reasonItem);

        JSONObject detailItem = new JSONObject();
        detailItem.set("id", XHS_DETAIL_WIDGET_ID);
        detailItem.set("type", "fieldList");
        detailItem.set("value", detailRows);
        formValues.add(detailItem);

        return formValues;
    }

    private void addXhsDetailRow(JSONArray rows, String changeType, String customerName, String subAccountId,
            String changeContent, String oldValue, String newValue) {
        JSONArray row = new JSONArray();
        row.add(buildFeishuFormItem(XHS_DETAIL_CHANGE_TYPE_WIDGET_ID, "input", changeType));
        row.add(buildFeishuFormItem(XHS_DETAIL_CUSTOMER_NAME_WIDGET_ID, "input", customerName));
        row.add(buildFeishuFormItem(XHS_DETAIL_SUB_ACCOUNT_ID_WIDGET_ID, "input", subAccountId));
        row.add(buildFeishuFormItem(XHS_DETAIL_CHANGE_CONTENT_WIDGET_ID, "input", changeContent));
        row.add(buildFeishuFormItem(XHS_DETAIL_OLD_VALUE_WIDGET_ID, "textarea", oldValue));
        row.add(buildFeishuFormItem(XHS_DETAIL_NEW_VALUE_WIDGET_ID, "textarea", newValue));
        rows.add(row);
    }

    private JSONObject buildFeishuFormItem(String widgetId, String type, String value) {
        JSONObject item = new JSONObject();
        item.set("id", widgetId);
        item.set("type", type);
        item.set("value", value == null ? "" : value);
        return item;
    }

    private void addXhsBasicFieldRows(JSONArray rows, String accountName, String accountId, PoliceEntity oldData,
            PoliceEntity newData) {
        addXhsBasicFieldRow(rows, accountName, accountId, "子账户ID", oldData.getSubAccountId(), newData.getSubAccountId());
        addXhsBasicFieldRow(rows, accountName, accountId, "子账户名称", oldData.getSubAccountName(), newData.getSubAccountName());
        addXhsBasicFieldRow(rows, accountName, accountId, "集团名称", oldData.getCustomerShortName(), newData.getCustomerShortName());
        addXhsBasicFieldRow(rows, accountName, accountId, "打款方列表", oldData.getPayCompany(), newData.getPayCompany());
        addXhsBasicFieldRow(rows, accountName, accountId, "开户时间", oldData.getOpenDate(), newData.getOpenDate());
        addXhsBasicFieldRow(rows, accountName, accountId, "客户主体", oldData.getCustomer(), newData.getCustomer());
        addXhsBasicFieldRow(rows, accountName, accountId, "客户类型", oldData.getCustomerType(), newData.getCustomerType());
        addXhsBasicFieldRow(rows, accountName, accountId, "合作状态", oldData.getCooperateStatus(), newData.getCooperateStatus());
        addXhsBasicFieldRow(rows, accountName, accountId, "商务", oldData.getBusinessman(), newData.getBusinessman());
        addXhsBasicFieldRow(rows, accountName, accountId, "备注", oldData.getRemark(), newData.getRemark());
        addXhsBasicFieldRow(rows, accountName, accountId, "末消日期", oldData.getLastUseDate(), newData.getLastUseDate());
    }

    private void addXhsBasicFieldRow(JSONArray rows, String accountName, String accountId, String label,
            Object oldValue, Object newValue) {
        if (!Objects.equals(oldValue, newValue)) {
            addXhsDetailRow(rows, "修改", accountName, accountId, label, valueText(oldValue), valueText(newValue));
        }
    }

    private void addXhsApprovalDetailRows(JSONArray rows, String operationType, PoliceEntity oldData,
            PoliceEntity newData) {
        PoliceEntity displayData = oldData != null ? oldData : newData;
        String accountName = displayData != null ? defaultText(displayData.getSubAccountName(), "未知") : "未知";
        String accountId = displayData != null ? defaultText(displayData.getSubAccountId(), "未知") : "未知";

        switch (operationType) {
            case "ADD":
                if (newData != null) {
                    addXhsDetailRow(rows, "新增", accountName, accountId, "默认返点", "无",
                            newData.getDefaultRebate() != null ? String.valueOf(newData.getDefaultRebate()) : "无");
                    addXhsDetailRow(rows, "新增", accountName, accountId, "单月返点", "无",
                            formatXhsRebatesForFeishu(newData.getMonthRebate()));
                    addXhsDetailRow(rows, "新增", accountName, accountId, "双月返点", "无",
                            formatXhsRebatesForFeishu(newData.getBiMonthRebate()));
                    addXhsDetailRow(rows, "新增", accountName, accountId, "垫付款", "无",
                            formatXhsAdvanceForFeishu(newData.getAdvancePayment()));
                }
                break;
            case "UPDATE":
                if (oldData != null && newData != null) {
                    addXhsBasicFieldRows(rows, accountName, accountId, oldData, newData);
                    if (!Objects.equals(oldData.getDefaultRebate(), newData.getDefaultRebate())) {
                        addXhsDetailRow(rows, "修改", accountName, accountId, "默认返点",
                                valueText(oldData.getDefaultRebate()), valueText(newData.getDefaultRebate()));
                    }
                    if (!Objects.equals(oldData.getMonthRebate(), newData.getMonthRebate())) {
                        addXhsDetailRow(rows, "修改", accountName, accountId, "单月返点",
                                formatChangedXhsRebatesForFeishu(oldData.getMonthRebate(), newData.getMonthRebate(), true),
                                formatChangedXhsRebatesForFeishu(oldData.getMonthRebate(), newData.getMonthRebate(), false));
                    }
                    if (!Objects.equals(oldData.getBiMonthRebate(), newData.getBiMonthRebate())) {
                        addXhsDetailRow(rows, "修改", accountName, accountId, "双月返点",
                                formatChangedXhsRebatesForFeishu(oldData.getBiMonthRebate(), newData.getBiMonthRebate(), true),
                                formatChangedXhsRebatesForFeishu(oldData.getBiMonthRebate(), newData.getBiMonthRebate(), false));
                    }
                    if (!Objects.equals(oldData.getAdvancePayment(), newData.getAdvancePayment())) {
                        addXhsDetailRow(rows, "修改", accountName, accountId, "垫付款",
                                formatChangedXhsAdvanceForFeishu(oldData.getAdvancePayment(), newData.getAdvancePayment(), true),
                                formatChangedXhsAdvanceForFeishu(oldData.getAdvancePayment(), newData.getAdvancePayment(), false));
                    }
                }
                break;
            case "DELETE":
                addXhsDetailRow(rows, "删除", accountName, accountId, "政策内容", "当前政策将被删除", "无");
                break;
            default:
                break;
        }
    }

    private void validateXhsPreviewBatch(XhsBatchPolicyApplyDTO batchDto) {
        if (batchDto == null || batchDto.getItems() == null || batchDto.getItems().isEmpty()) {
            throw new RuntimeException("批量操作列表不能为空！");
        }
        if (batchDto.getItems().size() > 30) {
            throw new RuntimeException("单次批量提交最多支持 30 条操作记录！");
        }
    }

    private BatchPolicyDiffPreviewVO buildXhsBatchDiffPreview(XhsBatchPolicyApplyDTO batchDto) {
        BatchPolicyDiffPreviewVO preview = new BatchPolicyDiffPreviewVO();
        preview.setTitle("小红书-政策批量审批");
        preview.setApplyReason(batchDto.getApplyReason());
        preview.setTotal(batchDto.getItems().size());

        List<BatchPolicyDiffPreviewVO.Item> previewItems = new ArrayList<>();
        int index = 0;
        for (XhsBatchPolicyApplyDTO.BatchItem batchItem : batchDto.getItems()) {
            index++;
            if (batchItem == null || batchItem.getData() == null) {
                throw new RuntimeException("第 " + index + " 条操作数据不能为空！");
            }

            String opType = batchItem.getOperationType();
            PoliceEntity data = batchItem.getData();
            Long policyId = data.getId();

            BatchPolicyDiffPreviewVO.Item item = new BatchPolicyDiffPreviewVO.Item();
            item.setIndex(index);
            item.setOperationType(opType);
            item.setPolicyId(policyId);
            item.setFields(new ArrayList<>());

            switch (opType) {
                case "ADD":
                    item.setOperationLabel("新增");
                    item.setName(defaultText(data.getSubAccountName(), "新客户"));
                    item.setBizId(defaultText(data.getSubAccountId(), "待分配"));
                    addPreviewField(item, "默认返点", null, data.getDefaultRebate(), "ADD");
                    addPreviewField(item, "单月返点", null, formatXhsRebates(data.getMonthRebate()), "ADD");
                    addPreviewField(item, "双月返点", null, formatXhsRebates(data.getBiMonthRebate()), "ADD");
                    addPreviewField(item, "垫付款", null, formatXhsAdvance(data.getAdvancePayment()), "ADD");
                    break;
                case "UPDATE":
                    if (policyId == null) {
                        throw new RuntimeException("第 " + index + " 条修改操作缺少 ID！");
                    }
                    PoliceEntity oldData = policeMapper.selectOneById(policyId);
                    if (oldData == null) {
                        throw new RuntimeException("第 " + index + " 条：未找到政策记录 ID=" + policyId);
                    }
                    item.setOperationLabel("修改");
                    item.setName(defaultText(oldData.getSubAccountName(), "未知"));
                    item.setBizId(defaultText(oldData.getSubAccountId(), "未知"));
                    addChangedXhsBasicPreviewFields(item, oldData, data);
                    addChangedPreviewField(item, "默认返点", oldData.getDefaultRebate(), data.getDefaultRebate());
                    addChangedXhsRebatePreviewField(item, "单月返点", oldData.getMonthRebate(), data.getMonthRebate());
                    addChangedXhsRebatePreviewField(item, "双月返点", oldData.getBiMonthRebate(), data.getBiMonthRebate());
                    addChangedXhsAdvancePreviewField(item, oldData.getAdvancePayment(), data.getAdvancePayment());
                    if (item.getFields().isEmpty()) {
                        addPreviewField(item, "变更内容", "无变化", "无变化", "UNCHANGED");
                    }
                    break;
                case "DELETE":
                    if (policyId == null) {
                        throw new RuntimeException("第 " + index + " 条删除操作缺少 ID！");
                    }
                    PoliceEntity delData = policeMapper.selectOneById(policyId);
                    if (delData == null) {
                        throw new RuntimeException("第 " + index + " 条：未找到要删除的政策记录 ID=" + policyId);
                    }
                    item.setOperationLabel("删除");
                    item.setName(defaultText(delData.getSubAccountName(), "未知"));
                    item.setBizId(defaultText(delData.getSubAccountId(), "未知"));
                    addPreviewField(item, "删除政策", "当前政策将被删除", "无", "DELETE");
                    break;
                default:
                    throw new RuntimeException("第 " + index + " 条：不支持的操作类型 " + opType);
            }

            previewItems.add(item);
        }

        preview.setItems(previewItems);
        return preview;
    }

    private void addChangedPreviewField(BatchPolicyDiffPreviewVO.Item item, String label, Object beforeValue, Object afterValue) {
        if (!Objects.equals(beforeValue, afterValue)) {
            addPreviewField(item, label, beforeValue, afterValue, "UPDATE");
        }
    }

    private void addChangedXhsBasicPreviewFields(BatchPolicyDiffPreviewVO.Item item, PoliceEntity oldData,
            PoliceEntity newData) {
        addChangedPreviewField(item, "子账户ID", oldData.getSubAccountId(), newData.getSubAccountId());
        addChangedPreviewField(item, "子账户名称", oldData.getSubAccountName(), newData.getSubAccountName());
        addChangedPreviewField(item, "集团名称", oldData.getCustomerShortName(), newData.getCustomerShortName());
        addChangedPreviewField(item, "打款方列表", oldData.getPayCompany(), newData.getPayCompany());
        addChangedPreviewField(item, "开户时间", oldData.getOpenDate(), newData.getOpenDate());
        addChangedPreviewField(item, "客户主体", oldData.getCustomer(), newData.getCustomer());
        addChangedPreviewField(item, "客户类型", oldData.getCustomerType(), newData.getCustomerType());
        addChangedPreviewField(item, "合作状态", oldData.getCooperateStatus(), newData.getCooperateStatus());
        addChangedPreviewField(item, "商务", oldData.getBusinessman(), newData.getBusinessman());
        addChangedPreviewField(item, "备注", oldData.getRemark(), newData.getRemark());
        addChangedPreviewField(item, "末消日期", oldData.getLastUseDate(), newData.getLastUseDate());
    }

    private void addChangedXhsRebatePreviewField(BatchPolicyDiffPreviewVO.Item item, String label,
            List<com.cool.modules.xhs.entity.util.XhsRebate> oldList,
            List<com.cool.modules.xhs.entity.util.XhsRebate> newList) {
        if (!Objects.equals(oldList, newList)) {
            addPreviewField(item, label,
                    formatChangedXhsRebatesForFeishu(oldList, newList, true),
                    formatChangedXhsRebatesForFeishu(oldList, newList, false),
                    "UPDATE");
        }
    }

    private void addChangedXhsAdvancePreviewField(BatchPolicyDiffPreviewVO.Item item,
            List<com.cool.modules.xhs.entity.util.XhsAdvancePayment> oldList,
            List<com.cool.modules.xhs.entity.util.XhsAdvancePayment> newList) {
        if (!Objects.equals(oldList, newList)) {
            addPreviewField(item, "垫付款",
                    formatChangedXhsAdvanceForFeishu(oldList, newList, true),
                    formatChangedXhsAdvanceForFeishu(oldList, newList, false),
                    "UPDATE");
        }
    }

    private void addPreviewField(BatchPolicyDiffPreviewVO.Item item, String label, Object beforeValue, Object afterValue, String changeType) {
        BatchPolicyDiffPreviewVO.DiffField field = new BatchPolicyDiffPreviewVO.DiffField();
        field.setLabel(label);
        field.setBeforeValue(beforeValue);
        field.setAfterValue(afterValue);
        field.setBeforeText(valueText(beforeValue));
        field.setAfterText(valueText(afterValue));
        field.setChangeType(changeType);
        item.getFields().add(field);
    }

    private String valueText(Object value) {
        return value == null ? "无" : String.valueOf(value);
    }

    private String defaultText(String value, String fallback) {
        return cn.hutool.core.util.StrUtil.isBlank(value) ? fallback : value;
    }

    private boolean hasXhsBasicFieldChanged(PoliceEntity oldData, PoliceEntity newData) {
        return !Objects.equals(oldData.getSubAccountId(), newData.getSubAccountId())
                || !Objects.equals(oldData.getSubAccountName(), newData.getSubAccountName())
                || !Objects.equals(oldData.getCustomerShortName(), newData.getCustomerShortName())
                || !Objects.equals(oldData.getPayCompany(), newData.getPayCompany())
                || !Objects.equals(oldData.getOpenDate(), newData.getOpenDate())
                || !Objects.equals(oldData.getCustomer(), newData.getCustomer())
                || !Objects.equals(oldData.getCustomerType(), newData.getCustomerType())
                || !Objects.equals(oldData.getCooperateStatus(), newData.getCooperateStatus())
                || !Objects.equals(oldData.getBusinessman(), newData.getBusinessman())
                || !Objects.equals(oldData.getRemark(), newData.getRemark())
                || !Objects.equals(oldData.getLastUseDate(), newData.getLastUseDate());
    }

    private String formatXhsRebates(List<com.cool.modules.xhs.entity.util.XhsRebate> list) {
        if (list == null || list.isEmpty()) {
            return "无";
        }
        java.time.format.DateTimeFormatter formatter = java.time.format.DateTimeFormatter.ofPattern("MM-dd");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            com.cool.modules.xhs.entity.util.XhsRebate item = list.get(i);
            if (item == null) {
                continue;
            }
            String startStr = item.getStartDate() != null ? item.getStartDate().format(formatter) : "?";
            String endStr = item.getEndDate() != null ? item.getEndDate().format(formatter) : "?";
            Double num = item.getRebateNum();
            String numStr = num != null ? String.valueOf(num) : "?";
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append("[").append(startStr).append("~").append(endStr).append(": ").append(numStr).append("]");
        }
        return sb.length() == 0 ? "无" : sb.toString();
    }

    private String formatXhsRebatesForFeishu(List<com.cool.modules.xhs.entity.util.XhsRebate> list) {
        if (list == null || list.isEmpty()) {
            return "无";
        }
        java.time.format.DateTimeFormatter formatter = java.time.format.DateTimeFormatter.ofPattern("MM-dd");
        StringBuilder sb = new StringBuilder();
        for (com.cool.modules.xhs.entity.util.XhsRebate item : list) {
            if (item == null) {
                continue;
            }
            String startStr = item.getStartDate() != null ? item.getStartDate().format(formatter) : "?";
            String endStr = item.getEndDate() != null ? item.getEndDate().format(formatter) : "?";
            Double num = item.getRebateNum();
            String numStr = num != null ? String.valueOf(num) : "?";
            if (sb.length() > 0) {
                sb.append("\n");
            }
            sb.append(startStr).append("~").append(endStr).append(": ").append(numStr);
        }
        return sb.length() == 0 ? "无" : sb.toString();
    }

    private String formatChangedXhsRebatesForFeishu(List<com.cool.modules.xhs.entity.util.XhsRebate> oldList,
            List<com.cool.modules.xhs.entity.util.XhsRebate> newList, boolean beforeSide) {
        StringBuilder sb = new StringBuilder();
        int maxSize = Math.max(oldList == null ? 0 : oldList.size(), newList == null ? 0 : newList.size());
        for (int i = 0; i < maxSize; i++) {
            com.cool.modules.xhs.entity.util.XhsRebate oldItem = oldList != null && i < oldList.size() ? oldList.get(i) : null;
            com.cool.modules.xhs.entity.util.XhsRebate newItem = newList != null && i < newList.size() ? newList.get(i) : null;
            if (Objects.equals(oldItem, newItem)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("\n");
            }
            sb.append(formatXhsRebateLine(beforeSide ? oldItem : newItem, oldItem, newItem));
        }
        return sb.length() == 0 ? "无" : sb.toString();
    }

    private String formatXhsRebateLine(com.cool.modules.xhs.entity.util.XhsRebate item,
            com.cool.modules.xhs.entity.util.XhsRebate oldItem,
            com.cool.modules.xhs.entity.util.XhsRebate newItem) {
        if (item == null) {
            return "无";
        }
        String range = formatDateRange(item.getStartDate(), item.getEndDate());
        if ("?~?".equals(range)) {
            com.cool.modules.xhs.entity.util.XhsRebate fallback = oldItem != null ? oldItem : newItem;
            range = fallback == null ? "?~?" : formatDateRange(fallback.getStartDate(), fallback.getEndDate());
        }
        return range + ": " + (item.getRebateNum() != null ? item.getRebateNum() : "?");
    }

    private String formatXhsAdvance(List<com.cool.modules.xhs.entity.util.XhsAdvancePayment> list) {
        if (list == null || list.isEmpty()) {
            return "无";
        }
        java.time.format.DateTimeFormatter formatter = java.time.format.DateTimeFormatter.ofPattern("MM-dd");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            com.cool.modules.xhs.entity.util.XhsAdvancePayment item = list.get(i);
            if (item == null) {
                continue;
            }
            String startStr = item.getStartDate() != null ? item.getStartDate().format(formatter) : "?";
            String endStr = item.getEndDate() != null ? item.getEndDate().format(formatter) : "?";
            String adv = item.getAdvancePayment();
            String advStr = adv != null ? adv : "?";
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append("[").append(startStr).append("~").append(endStr).append(": ").append(advStr).append("]");
        }
        return sb.length() == 0 ? "无" : sb.toString();
    }

    private String formatChangedXhsAdvanceForFeishu(List<com.cool.modules.xhs.entity.util.XhsAdvancePayment> oldList,
            List<com.cool.modules.xhs.entity.util.XhsAdvancePayment> newList, boolean beforeSide) {
        StringBuilder sb = new StringBuilder();
        int maxSize = Math.max(oldList == null ? 0 : oldList.size(), newList == null ? 0 : newList.size());
        for (int i = 0; i < maxSize; i++) {
            com.cool.modules.xhs.entity.util.XhsAdvancePayment oldItem = oldList != null && i < oldList.size() ? oldList.get(i) : null;
            com.cool.modules.xhs.entity.util.XhsAdvancePayment newItem = newList != null && i < newList.size() ? newList.get(i) : null;
            if (Objects.equals(oldItem, newItem)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("\n");
            }
            sb.append(formatXhsAdvanceLine(beforeSide ? oldItem : newItem, oldItem, newItem));
        }
        return sb.length() == 0 ? "无" : sb.toString();
    }

    private String formatXhsAdvanceLine(com.cool.modules.xhs.entity.util.XhsAdvancePayment item,
            com.cool.modules.xhs.entity.util.XhsAdvancePayment oldItem,
            com.cool.modules.xhs.entity.util.XhsAdvancePayment newItem) {
        if (item == null) {
            return "无";
        }
        String range = formatDateRange(item.getStartDate(), item.getEndDate());
        if ("?~?".equals(range)) {
            com.cool.modules.xhs.entity.util.XhsAdvancePayment fallback = oldItem != null ? oldItem : newItem;
            range = fallback == null ? "?~?" : formatDateRange(fallback.getStartDate(), fallback.getEndDate());
        }
        return range + ": " + (item.getAdvancePayment() != null ? item.getAdvancePayment() : "?");
    }

    private String formatDateRange(LocalDate startDate, LocalDate endDate) {
        java.time.format.DateTimeFormatter formatter = java.time.format.DateTimeFormatter.ofPattern("MM-dd");
        String startStr = startDate != null ? startDate.format(formatter) : "?";
        String endStr = endDate != null ? endDate.format(formatter) : "?";
        return startStr + "~" + endStr;
    }

    private String formatXhsAdvanceForFeishu(List<com.cool.modules.xhs.entity.util.XhsAdvancePayment> list) {
        if (list == null || list.isEmpty()) {
            return "无";
        }
        java.time.format.DateTimeFormatter formatter = java.time.format.DateTimeFormatter.ofPattern("MM-dd");
        StringBuilder sb = new StringBuilder();
        for (com.cool.modules.xhs.entity.util.XhsAdvancePayment item : list) {
            if (item == null) {
                continue;
            }
            String startStr = item.getStartDate() != null ? item.getStartDate().format(formatter) : "?";
            String endStr = item.getEndDate() != null ? item.getEndDate().format(formatter) : "?";
            String adv = item.getAdvancePayment();
            String advStr = adv != null ? adv : "?";
            if (sb.length() > 0) {
                sb.append("\n");
            }
            sb.append(startStr).append("~").append(endStr).append(": ").append(advStr);
        }
        return sb.length() == 0 ? "无" : sb.toString();
    }
}
