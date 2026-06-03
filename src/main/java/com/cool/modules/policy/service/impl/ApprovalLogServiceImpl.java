package com.cool.modules.policy.service.impl;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.util.CoolSecurityUtil;
import com.cool.modules.base.entity.sys.BaseSysUserEntity;
import com.cool.modules.base.mapper.sys.BaseSysUserMapper;
import com.cool.modules.policy.dto.QuWeiBatchPolicyApplyDTO;
import com.cool.modules.policy.entity.ApprovalLogEntity;
import com.cool.modules.policy.entity.PolQuWeiEntity;
import com.cool.modules.policy.mapper.ApprovalLogMapper;
import com.cool.modules.policy.mapper.PolQuWeiMapper;
import com.cool.modules.policy.service.ApprovalLogService;
import com.cool.modules.policy.service.FeishuService;
import com.cool.modules.policy.vo.BatchPolicyDiffPreviewVO;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import jakarta.annotation.Resource;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
public class ApprovalLogServiceImpl extends BaseServiceImpl<ApprovalLogMapper, ApprovalLogEntity>
        implements ApprovalLogService {

    private static final String QW_APPROVAL_CODE = "DA65FEB1-B61F-4B1A-87EE-694C971A7DA0";
    private static final String QW_APPLY_REASON_WIDGET_ID = "widget17793497506650001";
    private static final String QW_DETAIL_WIDGET_ID = "widget17793483276100001";
    private static final String QW_DETAIL_CHANGE_TYPE_WIDGET_ID = "widget17793483315690001";
    private static final String QW_DETAIL_CUSTOMER_NAME_WIDGET_ID = "widget17793483536010001";
    private static final String QW_DETAIL_ACCOUNT_TYPE_WIDGET_ID = "widget17793483570570001";
    private static final String QW_DETAIL_CHANGE_CONTENT_WIDGET_ID = "widget17793483633130001";
    private static final String QW_DETAIL_OLD_VALUE_WIDGET_ID = "widget17793483887940001";
    private static final String QW_DETAIL_NEW_VALUE_WIDGET_ID = "widget17793483903370001";
    private static final boolean BLOCK_PARALLEL_APPROVAL = false;

    @Resource
    private PolQuWeiMapper polQuWeiMapper;

    @Resource
    private FeishuService feishuService;

    @Resource
    private BaseSysUserMapper baseSysUserMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String submitPolicyApproval(String operationType, Long policyId, PolQuWeiEntity newData,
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
                    polQuWeiMapper.insert(newData);
                    break;
                case "UPDATE":
                    if (policyId != null) {
                        newData.setId(policyId);
                        polQuWeiMapper.update(newData);
                    }
                    break;
                case "DELETE":
                    if (policyId != null) {
                        polQuWeiMapper.deleteById(policyId);
                    }
                    break;
            }
            return "NO_APPROVAL_REQUIRED";
        }

        // 🌟 拦截非授权发起人
        if (currentUser != null) {
            String name = currentUser.getName();
            List<String> allowedNames = java.util.Arrays.asList("宋莉莉", "陈韩", "周卓丽");
            if (name == null || !allowedNames.contains(name)) {
                throw new com.cool.core.exception.CoolException("您没有发起政策审批的权限！仅限宋莉莉、陈韩、周卓丽等指定人员发起。");
            }
        }

        // ==========================================
        // 🚀 核心校验：针对"新增 (ADD)" (名称 + 账户类型查重)
        // ==========================================
        if ("ADD".equals(operationType)) {
            String advName = newData.getAdvertiserName();
            String accountType = newData.getAccountType();

            if (cn.hutool.core.util.StrUtil.isBlank(advName)) {
                throw new RuntimeException("广告主名称不能为空！");
            }
            if (cn.hutool.core.util.StrUtil.isBlank(accountType)) {
                throw new RuntimeException("账户类型不能为空！");
            }

            // 🌟 校验 1：业务表防重（名称 + 账户类型）
            long existCount = polQuWeiMapper.selectCountByQuery(QueryWrapper.create()
                    .eq(PolQuWeiEntity::getAdvertiserName, advName)
                    .eq(PolQuWeiEntity::getAccountType, accountType));
            if (existCount > 0) {
                throw new RuntimeException("校验失败：该广告主已存在【" + accountType + "】类型的政策，无法重复新增！");
            }

            // 🌟 校验 2：审批表防并发（名称 + 账户类型）
            long pendingCount = this.count(QueryWrapper.create()
                    .eq(ApprovalLogEntity::getOperationType, "ADD")
                    .eq(ApprovalLogEntity::getApprovalStatus, "PENDING")
                    .like(ApprovalLogEntity::getAfterContent, "\"advertiserName\":\"" + advName + "\"")
                    .like(ApprovalLogEntity::getAfterContent, "\"accountType\":\"" + accountType + "\""));
            if (BLOCK_PARALLEL_APPROVAL && pendingCount > 0) {
                throw new RuntimeException("校验失败：该广告主【" + accountType + "】类型的新增申请正在飞书审批中，请勿重复提交！");
            }
        }

        // 对于 UPDATE 操作：只有当返点或垫付款发生变更时才需要走飞书审批
        if ("UPDATE".equals(operationType) && policyId != null) {
            PolQuWeiEntity oldData = polQuWeiMapper.selectOneById(policyId);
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

            // 比较多个返点列表
            if (!rebateChanged) {
                if (oldData.getNowRebate() == null) {
                    rebateChanged = newData.getNowRebate() != null && !newData.getNowRebate().isEmpty();
                } else {
                    rebateChanged = !oldData.getNowRebate().equals(newData.getNowRebate());
                }
            }
            if (!rebateChanged) {
                if (oldData.getNowRebateA() == null) {
                    rebateChanged = newData.getNowRebateA() != null && !newData.getNowRebateA().isEmpty();
                } else {
                    rebateChanged = !oldData.getNowRebateA().equals(newData.getNowRebateA());
                }
            }
            if (!rebateChanged) {
                if (oldData.getNowRebateB() == null) {
                    rebateChanged = newData.getNowRebateB() != null && !newData.getNowRebateB().isEmpty();
                } else {
                    rebateChanged = !oldData.getNowRebateB().equals(newData.getNowRebateB());
                }
            }

            // 比较垫付款
            if (oldData.getAdvancePayment() == null) {
                advanceChanged = newData.getAdvancePayment() != null && !newData.getAdvancePayment().isEmpty();
            } else {
                advanceChanged = !oldData.getAdvancePayment().equals(newData.getAdvancePayment());
            }

            boolean basicChanged = hasQwBasicFieldChanged(oldData, newData);
            boolean approvalNeeded = basicChanged || rebateChanged || advanceChanged;

            if (!approvalNeeded) {
                // 不需要审批，直接更新并返回标识
                newData.setId(policyId);
                polQuWeiMapper.update(newData);
                return "NO_APPROVAL_REQUIRED";
            }

            // 需要审批时，进行并发校验
            long pendingCount = this.count(QueryWrapper.create()
                    .eq(ApprovalLogEntity::getPolicyId, policyId)
                    .eq(ApprovalLogEntity::getApprovalStatus, "PENDING"));
            if (BLOCK_PARALLEL_APPROVAL && pendingCount > 0) {
                throw new RuntimeException("该政策正在审批中，请等待审批结果后再操作！");
            }

            // 需要审批时，申请理由必须填写
            if (cn.hutool.core.util.StrUtil.isBlank(applyReason)) {
                throw new RuntimeException("修改政策内容需填写申请理由");
            }
        } else if (!"ADD".equals(operationType) && policyId != null) {
            // 其他情况（如 DELETE）保留原有并发校验
            long pendingCount = this.count(QueryWrapper.create()
                    .eq(ApprovalLogEntity::getPolicyId, policyId)
                    .eq(ApprovalLogEntity::getApprovalStatus, "PENDING"));
            if (BLOCK_PARALLEL_APPROVAL && pendingCount > 0) {
                throw new RuntimeException("该政策正在审批中，请等待审批结果后再操作！");
            }
        }

        String feishuUserId = null;
        if (currentUser != null) {
            System.out.println("\n====== [趣为审批流程] 准备发起飞书审批 ======");
            System.out.println("👉 当前登录系统账号 username: " + currentUser.getUsername());
            feishuUserId = currentUser.getFeiShuUserId();
            System.out.println("👉 数据库查询到关联的 feishuid: " + feishuUserId);
        }

        if (cn.hutool.core.util.StrUtil.isBlank(feishuUserId)) {
            throw new RuntimeException("当前登录账号未绑定飞书ID，无法发起审批！");
        }

        System.out.println("🚀 最终决定以 feishuid=" + feishuUserId + " 的身份发起趣为送审请求！");
        System.out.println("============================================\n");

        // 组装审批记录实体
        ApprovalLogEntity approvalLog = new ApprovalLogEntity();
        approvalLog.setOperationType(operationType);
        approvalLog.setPolicyId(policyId);
        approvalLog.setApprovalStatus("PENDING");
        approvalLog.setApplyReason(applyReason);
        approvalLog.setApplicantId(currentUserId);

        if (!"ADD".equals(operationType) && policyId != null) {
            PolQuWeiEntity oldData = polQuWeiMapper.selectOneById(policyId);
            approvalLog.setBeforeContent(oldData);
        }

        if (!"DELETE".equals(operationType)) {
            approvalLog.setAfterContent(newData);
        }

        this.save(approvalLog);

        JSONArray detailRows = new JSONArray();
        addQwApprovalDetailRows(detailRows, operationType, approvalLog.getBeforeContent(),
                approvalLog.getAfterContent());

        // 提交飞书审批，使用趣为专用审批码和明细表结构
        String instanceCode = feishuService.createApprovalInstance(
                feishuUserId, QW_APPROVAL_CODE, buildQwApprovalForm(applyReason, detailRows));

        approvalLog.setFeishuInstanceId(instanceCode);
        this.updateById(approvalLog);

        return instanceCode;
    }

    @Override
    public BatchPolicyDiffPreviewVO previewBatchPolicyApproval(QuWeiBatchPolicyApplyDTO batchDto) {
        validateQuWeiPreviewBatch(batchDto);
        return buildQuWeiBatchDiffPreview(batchDto);
    }

    // ==========================================
    // 🚀 批量审批提交（购物车模式 - 支持 ADD/UPDATE/DELETE 混合）
    // ==========================================
    @Override
    @Transactional(rollbackFor = Exception.class)
    public String submitBatchPolicyApproval(QuWeiBatchPolicyApplyDTO batchDto) {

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

        // 🔑 Admin 特权通道：直接批量执行所有操作
        if (isAdmin) {
            for (QuWeiBatchPolicyApplyDTO.BatchItem item : batchDto.getItems()) {
                PolQuWeiEntity data = item.getData();
                switch (item.getOperationType()) {
                    case "ADD":
                        data.setId(null);
                        polQuWeiMapper.insert(data);
                        break;
                    case "UPDATE":
                        if (data.getId() == null) {
                            throw new RuntimeException("修改操作缺少 ID（policyId）！");
                        }
                        polQuWeiMapper.update(data);
                        break;
                    case "DELETE":
                        if (data.getId() == null) {
                            throw new RuntimeException("删除操作缺少 ID（policyId）！");
                        }
                        polQuWeiMapper.deleteById(data.getId());
                        break;
                    default:
                        throw new RuntimeException("不支持的操作类型: " + item.getOperationType());
                }
            }
            System.out.println("🔑 [Admin特权] 直接批量执行 " + batchDto.getItems().size() + " 条趣为政策操作");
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
        List<ApprovalLogEntity> logList = new ArrayList<>();
        StringBuilder contentBuilder = new StringBuilder();
        contentBuilder.append("【趣为-政策批量审批】\n");
        contentBuilder.append("申请理由：").append(batchDto.getApplyReason()).append("\n");
        contentBuilder.append("操作数量：").append(batchDto.getItems().size()).append(" 条\n");
        contentBuilder.append("---\n");
        JSONArray detailRows = new JSONArray();

        int index = 0;
        for (QuWeiBatchPolicyApplyDTO.BatchItem item : batchDto.getItems()) {
            index++;
            String opType = item.getOperationType();
            PolQuWeiEntity data = item.getData();
            Long policyId = data != null ? data.getId() : null;

            // 并发校验（UPDATE/DELETE 需要）
            if (("UPDATE".equals(opType) || "DELETE".equals(opType)) && policyId != null) {
                long pendingCount = this.count(QueryWrapper.create()
                        .eq(ApprovalLogEntity::getPolicyId, policyId)
                        .eq(ApprovalLogEntity::getApprovalStatus, "PENDING"));
                if (BLOCK_PARALLEL_APPROVAL && pendingCount > 0) {
                    throw new RuntimeException("第 " + index + " 条：政策 ID=" + policyId + " 正在审批中，请等待后再操作！");
                }
            }

            // 构建审批日志
            ApprovalLogEntity approvalLog = new ApprovalLogEntity();
            approvalLog.setOperationType(opType);
            approvalLog.setPolicyId(policyId);
            approvalLog.setApprovalStatus("PENDING");
            approvalLog.setApplyReason(batchDto.getApplyReason());
            approvalLog.setApplicantId(currentUserId);

            // 根据操作类型填充 before/after 内容
            String advName = "未知";
            String advId = "未知";
            switch (opType) {
                case "ADD":
                    approvalLog.setAfterContent(data);
                    advName = data.getAdvertiserName() != null ? data.getAdvertiserName() : "新广告主";
                    advId = data.getAdvertiserId() != null ? String.valueOf(data.getAdvertiserId()) : "待分配";
                    break;
                case "UPDATE":
                    if (policyId == null) {
                        throw new RuntimeException("第 " + index + " 条修改操作缺少 ID！");
                    }
                    PolQuWeiEntity oldData = polQuWeiMapper.selectOneById(policyId);
                    if (oldData == null) {
                        throw new RuntimeException("第 " + index + " 条：未找到政策记录 ID=" + policyId);
                    }
                    approvalLog.setBeforeContent(oldData);
                    approvalLog.setAfterContent(data);
                    advName = oldData.getAdvertiserName() != null ? oldData.getAdvertiserName() : "未知";
                    advId = oldData.getAdvertiserId() != null ? String.valueOf(oldData.getAdvertiserId()) : "未知";
                    break;
                case "DELETE":
                    if (policyId == null) {
                        throw new RuntimeException("第 " + index + " 条删除操作缺少 ID！");
                    }
                    PolQuWeiEntity delData = polQuWeiMapper.selectOneById(policyId);
                    if (delData == null) {
                        throw new RuntimeException("第 " + index + " 条：未找到要删除的政策记录 ID=" + policyId);
                    }
                    approvalLog.setBeforeContent(delData);
                    advName = delData.getAdvertiserName() != null ? delData.getAdvertiserName() : "未知";
                    advId = delData.getAdvertiserId() != null ? String.valueOf(delData.getAdvertiserId()) : "未知";
                    break;
                default:
                    throw new RuntimeException("第 " + index + " 条：不支持的操作类型 " + opType);
            }

            this.save(approvalLog);
            logList.add(approvalLog);

            // 针对 ADD, DELETE, UPDATE 动态生成高可读性的明细文本，直观展示资金字段变更差异
            switch (opType) {
                case "ADD":
                    contentBuilder.append(index).append(". 【新增】广告主: ").append(advName).append(" (ID:").append(advId).append(")\n");
                    contentBuilder.append("  - 默认返点: ").append(data.getDefaultRebate() != null ? data.getDefaultRebate() : "无").append("\n");
                    contentBuilder.append("  - 现有返点: ").append(formatQwRebates(data.getNowRebate())).append("\n");
                    contentBuilder.append("  - 现有返点-A: ").append(formatQwRebates(data.getNowRebateA())).append("\n");
                    contentBuilder.append("  - 现有返点-B: ").append(formatQwRebates(data.getNowRebateB())).append("\n");
                    contentBuilder.append("  - 垫付款: ").append(formatQwAdvance(data.getAdvancePayment())).append("\n");
                    addQwApprovalDetailRows(detailRows, opType, null, data);
                    break;
                case "DELETE":
                    contentBuilder.append(index).append(". 【删除】广告主: ").append(advName).append(" (ID:").append(advId).append(")\n");
                    addQwApprovalDetailRows(detailRows, opType, approvalLog.getBeforeContent(), null);
                    break;
                case "UPDATE":
                    contentBuilder.append(index).append(". 【修改】广告主: ").append(advName).append(" (ID:").append(advId).append(")\n");
                    PolQuWeiEntity oldData = approvalLog.getBeforeContent();
                    addQwBasicFieldRows(detailRows, advName, oldData.getAccountType(), oldData, data);
                    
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
                        addQwDetailRow(detailRows, "修改", advName, oldData.getAccountType(), "默认返点",
                                valueText(oldDef), valueText(newDef));
                    }

                    // 现有返点对比
                    String oldNowStr = formatQwRebates(oldData.getNowRebate());
                    String newNowStr = formatQwRebates(data.getNowRebate());
                    if (!oldNowStr.equals(newNowStr)) {
                        contentBuilder.append("  - 现有返点: ")
                                .append(oldNowStr)
                                .append(" -> ")
                                .append(newNowStr)
                                .append("\n");
                        addQwDetailRow(detailRows, "修改", advName, oldData.getAccountType(), "现有返点",
                                formatChangedQwRebatesForFeishu(oldData.getNowRebate(), data.getNowRebate(), true),
                                formatChangedQwRebatesForFeishu(oldData.getNowRebate(), data.getNowRebate(), false));
                    }

                    // 现有返点-A对比
                    String oldNowAStr = formatQwRebates(oldData.getNowRebateA());
                    String newNowAStr = formatQwRebates(data.getNowRebateA());
                    if (!oldNowAStr.equals(newNowAStr)) {
                        contentBuilder.append("  - 现有返点-A: ")
                                .append(oldNowAStr)
                                .append(" -> ")
                                .append(newNowAStr)
                                .append("\n");
                        addQwDetailRow(detailRows, "修改", advName, oldData.getAccountType(), "现有返点-A",
                                formatChangedQwRebatesForFeishu(oldData.getNowRebateA(), data.getNowRebateA(), true),
                                formatChangedQwRebatesForFeishu(oldData.getNowRebateA(), data.getNowRebateA(), false));
                    }

                    // 现有返点-B对比
                    String oldNowBStr = formatQwRebates(oldData.getNowRebateB());
                    String newNowBStr = formatQwRebates(data.getNowRebateB());
                    if (!oldNowBStr.equals(newNowBStr)) {
                        contentBuilder.append("  - 现有返点-B: ")
                                .append(oldNowBStr)
                                .append(" -> ")
                                .append(newNowBStr)
                                .append("\n");
                        addQwDetailRow(detailRows, "修改", advName, oldData.getAccountType(), "现有返点-B",
                                formatChangedQwRebatesForFeishu(oldData.getNowRebateB(), data.getNowRebateB(), true),
                                formatChangedQwRebatesForFeishu(oldData.getNowRebateB(), data.getNowRebateB(), false));
                    }

                    // 垫付款对比
                    String oldAdvanceStr = formatQwAdvance(oldData.getAdvancePayment());
                    String newAdvanceStr = formatQwAdvance(data.getAdvancePayment());
                    if (!oldAdvanceStr.equals(newAdvanceStr)) {
                        contentBuilder.append("  - 垫付款: ")
                                .append(oldAdvanceStr)
                                .append(" -> ")
                                .append(newAdvanceStr)
                                .append("\n");
                        addQwDetailRow(detailRows, "修改", advName, oldData.getAccountType(), "垫付款",
                                formatChangedQwAdvanceForFeishu(oldData.getAdvancePayment(), data.getAdvancePayment(), true),
                                formatChangedQwAdvanceForFeishu(oldData.getAdvancePayment(), data.getAdvancePayment(), false));
                    }
                    break;
            }
        }

        // 7. 调用飞书创建审批实例（使用趣为专用审批码）
        String instanceCode = feishuService.createApprovalInstance(
                feishuUserId, QW_APPROVAL_CODE, buildQwApprovalForm(batchDto.getApplyReason(), detailRows));

        // 8. 回填 feishuInstanceId
        for (ApprovalLogEntity log : logList) {
            log.setFeishuInstanceId(instanceCode);
            this.updateById(log);
        }

        System.out.println("🚀 [趣为批量审批] 已提交 " + logList.size() + " 条操作，飞书实例: " + instanceCode);

        return instanceCode;
    }

    // ==========================================
    // 🔄 飞书回调处理（批量兼容 + 全操作类型支持）
    // ==========================================
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void processFeishuCallback(String instanceCode, boolean isApproved, String rejectReason) {
        List<ApprovalLogEntity> approvalLogs = this.list(QueryWrapper.create()
                .eq(ApprovalLogEntity::getFeishuInstanceId, instanceCode));

        if (approvalLogs == null || approvalLogs.isEmpty()) {
            throw new RuntimeException("未找到对应的审批记录：" + instanceCode);
        }

        for (ApprovalLogEntity approvalLog : approvalLogs) {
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
            PolQuWeiEntity afterData = approvalLog.getAfterContent();

            try {
                switch (opType) {
                    case "ADD":
                        afterData.setId(null);
                        polQuWeiMapper.insert(afterData);
                        break;
                    case "UPDATE":
                        afterData.setId(approvalLog.getPolicyId());
                        polQuWeiMapper.update(afterData);
                        break;
                    case "DELETE":
                        polQuWeiMapper.deleteById(approvalLog.getPolicyId());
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

    private JSONArray buildQwApprovalForm(String applyReason, JSONArray detailRows) {
        JSONArray formValues = new JSONArray();

        JSONObject reasonItem = new JSONObject();
        reasonItem.set("id", QW_APPLY_REASON_WIDGET_ID);
        reasonItem.set("type", "textarea");
        reasonItem.set("value", applyReason == null ? "" : applyReason);
        formValues.add(reasonItem);

        JSONObject detailItem = new JSONObject();
        detailItem.set("id", QW_DETAIL_WIDGET_ID);
        detailItem.set("type", "fieldList");
        detailItem.set("value", detailRows);
        formValues.add(detailItem);

        return formValues;
    }

    private void addQwDetailRow(JSONArray rows, String changeType, String customerName, String accountType,
            String changeContent, String oldValue, String newValue) {
        JSONArray row = new JSONArray();
        row.add(buildFeishuFormItem(QW_DETAIL_CHANGE_TYPE_WIDGET_ID, "input", changeType));
        row.add(buildFeishuFormItem(QW_DETAIL_CUSTOMER_NAME_WIDGET_ID, "input", customerName));
        row.add(buildFeishuFormItem(QW_DETAIL_ACCOUNT_TYPE_WIDGET_ID, "input", accountType));
        row.add(buildFeishuFormItem(QW_DETAIL_CHANGE_CONTENT_WIDGET_ID, "input", changeContent));
        row.add(buildFeishuFormItem(QW_DETAIL_OLD_VALUE_WIDGET_ID, "textarea", oldValue));
        row.add(buildFeishuFormItem(QW_DETAIL_NEW_VALUE_WIDGET_ID, "textarea", newValue));
        rows.add(row);
    }

    private JSONObject buildFeishuFormItem(String widgetId, String type, String value) {
        JSONObject item = new JSONObject();
        item.set("id", widgetId);
        item.set("type", type);
        item.set("value", value == null ? "" : value);
        return item;
    }

    private void addQwBasicFieldRows(JSONArray rows, String customerName, String accountType, PolQuWeiEntity oldData,
            PolQuWeiEntity newData) {
        addQwBasicFieldRow(rows, customerName, accountType, "广告主ID", oldData.getAdvertiserId(), newData.getAdvertiserId());
        addQwBasicFieldRow(rows, customerName, accountType, "广告主名称", oldData.getAdvertiserName(), newData.getAdvertiserName());
        addQwBasicFieldRow(rows, customerName, accountType, "集团名称", oldData.getAbbreviation(), newData.getAbbreviation());
        addQwBasicFieldRow(rows, customerName, accountType, "开户时间", oldData.getOpenDate(), newData.getOpenDate());
        addQwBasicFieldRow(rows, customerName, accountType, "商务", oldData.getBusinessman(), newData.getBusinessman());
        addQwBasicFieldRow(rows, customerName, accountType, "标签", oldData.getTag(), newData.getTag());
        addQwBasicFieldRow(rows, customerName, accountType, "是否千川品牌库", oldData.getIsQianchuan(), newData.getIsQianchuan());
        addQwBasicFieldRow(rows, customerName, accountType, "AM", oldData.getAm(), newData.getAm());
        addQwBasicFieldRow(rows, customerName, accountType, "客户等级", oldData.getAdvertiserLevel(), newData.getAdvertiserLevel());
        addQwBasicFieldRow(rows, customerName, accountType, "合作状态", oldData.getCooperationStatus(), newData.getCooperationStatus());
        addQwBasicFieldRow(rows, customerName, accountType, "充值方式", oldData.getPayMethods(), newData.getPayMethods());
        addQwBasicFieldRow(rows, customerName, accountType, "二代-名称", oldData.getSecondName(), newData.getSecondName());
        addQwBasicFieldRow(rows, customerName, accountType, "账户类型", oldData.getAccountType(), newData.getAccountType());
        addQwBasicFieldRow(rows, customerName, accountType, "是否长期", oldData.getIsLongTime(), newData.getIsLongTime());
        addQwBasicFieldRow(rows, customerName, accountType, "备注", oldData.getRemark(), newData.getRemark());
    }

    private void addQwBasicFieldRow(JSONArray rows, String customerName, String accountType, String label,
            Object oldValue, Object newValue) {
        if (!Objects.equals(oldValue, newValue)) {
            addQwDetailRow(rows, "修改", customerName, accountType, label, valueText(oldValue), valueText(newValue));
        }
    }

    private void addQwApprovalDetailRows(JSONArray rows, String operationType, PolQuWeiEntity oldData,
            PolQuWeiEntity newData) {
        PolQuWeiEntity displayData = oldData != null ? oldData : newData;
        String customerName = displayData != null ? defaultText(displayData.getAdvertiserName(), "未知") : "未知";
        String accountType = displayData != null ? defaultText(displayData.getAccountType(), "未知") : "未知";

        switch (operationType) {
            case "ADD":
                if (newData != null) {
                    addQwDetailRow(rows, "新增", customerName, accountType, "默认返点", "无",
                            valueText(newData.getDefaultRebate()));
                    addQwDetailRow(rows, "新增", customerName, accountType, "现有返点", "无",
                            formatQwRebatesForFeishu(newData.getNowRebate()));
                    addQwDetailRow(rows, "新增", customerName, accountType, "现有返点-A", "无",
                            formatQwRebatesForFeishu(newData.getNowRebateA()));
                    addQwDetailRow(rows, "新增", customerName, accountType, "现有返点-B", "无",
                            formatQwRebatesForFeishu(newData.getNowRebateB()));
                    addQwDetailRow(rows, "新增", customerName, accountType, "垫付款", "无",
                            formatQwAdvanceForFeishu(newData.getAdvancePayment()));
                }
                break;
            case "UPDATE":
                if (oldData != null && newData != null) {
                    addQwBasicFieldRows(rows, customerName, accountType, oldData, newData);
                    if (!Objects.equals(oldData.getDefaultRebate(), newData.getDefaultRebate())) {
                        addQwDetailRow(rows, "修改", customerName, accountType, "默认返点",
                                valueText(oldData.getDefaultRebate()), valueText(newData.getDefaultRebate()));
                    }
                    if (!Objects.equals(oldData.getNowRebate(), newData.getNowRebate())) {
                        addQwDetailRow(rows, "修改", customerName, accountType, "现有返点",
                                formatChangedQwRebatesForFeishu(oldData.getNowRebate(), newData.getNowRebate(), true),
                                formatChangedQwRebatesForFeishu(oldData.getNowRebate(), newData.getNowRebate(), false));
                    }
                    if (!Objects.equals(oldData.getNowRebateA(), newData.getNowRebateA())) {
                        addQwDetailRow(rows, "修改", customerName, accountType, "现有返点-A",
                                formatChangedQwRebatesForFeishu(oldData.getNowRebateA(), newData.getNowRebateA(), true),
                                formatChangedQwRebatesForFeishu(oldData.getNowRebateA(), newData.getNowRebateA(), false));
                    }
                    if (!Objects.equals(oldData.getNowRebateB(), newData.getNowRebateB())) {
                        addQwDetailRow(rows, "修改", customerName, accountType, "现有返点-B",
                                formatChangedQwRebatesForFeishu(oldData.getNowRebateB(), newData.getNowRebateB(), true),
                                formatChangedQwRebatesForFeishu(oldData.getNowRebateB(), newData.getNowRebateB(), false));
                    }
                    if (!Objects.equals(oldData.getAdvancePayment(), newData.getAdvancePayment())) {
                        addQwDetailRow(rows, "修改", customerName, accountType, "垫付款",
                                formatChangedQwAdvanceForFeishu(oldData.getAdvancePayment(), newData.getAdvancePayment(), true),
                                formatChangedQwAdvanceForFeishu(oldData.getAdvancePayment(), newData.getAdvancePayment(), false));
                    }
                }
                break;
            case "DELETE":
                addQwDetailRow(rows, "删除", customerName, accountType, "政策内容", "当前政策将被删除", "无");
                break;
            default:
                break;
        }
    }

    private void validateQuWeiPreviewBatch(QuWeiBatchPolicyApplyDTO batchDto) {
        if (batchDto == null || batchDto.getItems() == null || batchDto.getItems().isEmpty()) {
            throw new RuntimeException("批量操作列表不能为空！");
        }
        if (batchDto.getItems().size() > 30) {
            throw new RuntimeException("单次批量提交最多支持 30 条操作记录！");
        }
    }

    private BatchPolicyDiffPreviewVO buildQuWeiBatchDiffPreview(QuWeiBatchPolicyApplyDTO batchDto) {
        BatchPolicyDiffPreviewVO preview = new BatchPolicyDiffPreviewVO();
        preview.setTitle("趣为-政策批量审批");
        preview.setApplyReason(batchDto.getApplyReason());
        preview.setTotal(batchDto.getItems().size());

        List<BatchPolicyDiffPreviewVO.Item> previewItems = new ArrayList<>();
        int index = 0;
        for (QuWeiBatchPolicyApplyDTO.BatchItem batchItem : batchDto.getItems()) {
            index++;
            if (batchItem == null || batchItem.getData() == null) {
                throw new RuntimeException("第 " + index + " 条操作数据不能为空！");
            }

            String opType = batchItem.getOperationType();
            PolQuWeiEntity data = batchItem.getData();
            Long policyId = data.getId();

            BatchPolicyDiffPreviewVO.Item item = new BatchPolicyDiffPreviewVO.Item();
            item.setIndex(index);
            item.setOperationType(opType);
            item.setPolicyId(policyId);
            item.setFields(new ArrayList<>());

            switch (opType) {
                case "ADD":
                    item.setOperationLabel("新增");
                    item.setName(defaultText(data.getAdvertiserName(), "新广告主"));
                    item.setBizId(data.getAdvertiserId() != null ? String.valueOf(data.getAdvertiserId()) : "待分配");
                    item.setAccountType(defaultText(data.getAccountType(), "未知"));
                    addPreviewField(item, "默认返点", null, data.getDefaultRebate(), "ADD");
                    addPreviewField(item, "现有返点", null, formatQwRebates(data.getNowRebate()), "ADD");
                    addPreviewField(item, "现有返点-A", null, formatQwRebates(data.getNowRebateA()), "ADD");
                    addPreviewField(item, "现有返点-B", null, formatQwRebates(data.getNowRebateB()), "ADD");
                    addPreviewField(item, "垫付款", null, formatQwAdvance(data.getAdvancePayment()), "ADD");
                    break;
                case "UPDATE":
                    if (policyId == null) {
                        throw new RuntimeException("第 " + index + " 条修改操作缺少 ID！");
                    }
                    PolQuWeiEntity oldData = polQuWeiMapper.selectOneById(policyId);
                    if (oldData == null) {
                        throw new RuntimeException("第 " + index + " 条：未找到政策记录 ID=" + policyId);
                    }
                    item.setOperationLabel("修改");
                    item.setName(defaultText(oldData.getAdvertiserName(), "未知"));
                    item.setBizId(oldData.getAdvertiserId() != null ? String.valueOf(oldData.getAdvertiserId()) : "未知");
                    item.setAccountType(defaultText(oldData.getAccountType(), "未知"));
                    addChangedQwBasicPreviewFields(item, oldData, data);
                    addChangedPreviewField(item, "默认返点", oldData.getDefaultRebate(), data.getDefaultRebate());
                    addChangedQwRebatePreviewField(item, "现有返点", oldData.getNowRebate(), data.getNowRebate());
                    addChangedQwRebatePreviewField(item, "现有返点-A", oldData.getNowRebateA(), data.getNowRebateA());
                    addChangedQwRebatePreviewField(item, "现有返点-B", oldData.getNowRebateB(), data.getNowRebateB());
                    addChangedQwAdvancePreviewField(item, oldData.getAdvancePayment(), data.getAdvancePayment());
                    if (item.getFields().isEmpty()) {
                        addPreviewField(item, "变更内容", "无变化", "无变化", "UNCHANGED");
                    }
                    break;
                case "DELETE":
                    if (policyId == null) {
                        throw new RuntimeException("第 " + index + " 条删除操作缺少 ID！");
                    }
                    PolQuWeiEntity delData = polQuWeiMapper.selectOneById(policyId);
                    if (delData == null) {
                        throw new RuntimeException("第 " + index + " 条：未找到要删除的政策记录 ID=" + policyId);
                    }
                    item.setOperationLabel("删除");
                    item.setName(defaultText(delData.getAdvertiserName(), "未知"));
                    item.setBizId(delData.getAdvertiserId() != null ? String.valueOf(delData.getAdvertiserId()) : "未知");
                    item.setAccountType(defaultText(delData.getAccountType(), "未知"));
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

    private void addChangedQwBasicPreviewFields(BatchPolicyDiffPreviewVO.Item item, PolQuWeiEntity oldData,
            PolQuWeiEntity newData) {
        addChangedPreviewField(item, "广告主ID", oldData.getAdvertiserId(), newData.getAdvertiserId());
        addChangedPreviewField(item, "广告主名称", oldData.getAdvertiserName(), newData.getAdvertiserName());
        addChangedPreviewField(item, "集团名称", oldData.getAbbreviation(), newData.getAbbreviation());
        addChangedPreviewField(item, "开户时间", oldData.getOpenDate(), newData.getOpenDate());
        addChangedPreviewField(item, "商务", oldData.getBusinessman(), newData.getBusinessman());
        addChangedPreviewField(item, "标签", oldData.getTag(), newData.getTag());
        addChangedPreviewField(item, "是否千川品牌库", oldData.getIsQianchuan(), newData.getIsQianchuan());
        addChangedPreviewField(item, "AM", oldData.getAm(), newData.getAm());
        addChangedPreviewField(item, "客户等级", oldData.getAdvertiserLevel(), newData.getAdvertiserLevel());
        addChangedPreviewField(item, "合作状态", oldData.getCooperationStatus(), newData.getCooperationStatus());
        addChangedPreviewField(item, "充值方式", oldData.getPayMethods(), newData.getPayMethods());
        addChangedPreviewField(item, "二代-名称", oldData.getSecondName(), newData.getSecondName());
        addChangedPreviewField(item, "账户类型", oldData.getAccountType(), newData.getAccountType());
        addChangedPreviewField(item, "是否长期", oldData.getIsLongTime(), newData.getIsLongTime());
        addChangedPreviewField(item, "备注", oldData.getRemark(), newData.getRemark());
    }

    private void addChangedQwRebatePreviewField(BatchPolicyDiffPreviewVO.Item item, String label,
            List<com.cool.modules.policy.entity.util.Rebate> oldList,
            List<com.cool.modules.policy.entity.util.Rebate> newList) {
        if (!Objects.equals(oldList, newList)) {
            addPreviewField(item, label,
                    formatChangedQwRebatesForFeishu(oldList, newList, true),
                    formatChangedQwRebatesForFeishu(oldList, newList, false),
                    "UPDATE");
        }
    }

    private void addChangedQwAdvancePreviewField(BatchPolicyDiffPreviewVO.Item item,
            List<com.cool.modules.policy.entity.util.AdvancePayment> oldList,
            List<com.cool.modules.policy.entity.util.AdvancePayment> newList) {
        if (!Objects.equals(oldList, newList)) {
            addPreviewField(item, "垫付款",
                    formatChangedQwAdvanceForFeishu(oldList, newList, true),
                    formatChangedQwAdvanceForFeishu(oldList, newList, false),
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

    private boolean hasQwBasicFieldChanged(PolQuWeiEntity oldData, PolQuWeiEntity newData) {
        return !Objects.equals(oldData.getAdvertiserId(), newData.getAdvertiserId())
                || !Objects.equals(oldData.getAdvertiserName(), newData.getAdvertiserName())
                || !Objects.equals(oldData.getAbbreviation(), newData.getAbbreviation())
                || !Objects.equals(oldData.getOpenDate(), newData.getOpenDate())
                || !Objects.equals(oldData.getBusinessman(), newData.getBusinessman())
                || !Objects.equals(oldData.getTag(), newData.getTag())
                || !Objects.equals(oldData.getIsQianchuan(), newData.getIsQianchuan())
                || !Objects.equals(oldData.getAm(), newData.getAm())
                || !Objects.equals(oldData.getAdvertiserLevel(), newData.getAdvertiserLevel())
                || !Objects.equals(oldData.getCooperationStatus(), newData.getCooperationStatus())
                || !Objects.equals(oldData.getPayMethods(), newData.getPayMethods())
                || !Objects.equals(oldData.getSecondName(), newData.getSecondName())
                || !Objects.equals(oldData.getAccountType(), newData.getAccountType())
                || !Objects.equals(oldData.getIsLongTime(), newData.getIsLongTime())
                || !Objects.equals(oldData.getRemark(), newData.getRemark());
    }

    private String formatQwRebates(List<com.cool.modules.policy.entity.util.Rebate> list) {
        if (list == null || list.isEmpty()) {
            return "无";
        }
        java.time.format.DateTimeFormatter formatter = java.time.format.DateTimeFormatter.ofPattern("MM-dd");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            com.cool.modules.policy.entity.util.Rebate item = list.get(i);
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

    private String formatQwRebatesForFeishu(List<com.cool.modules.policy.entity.util.Rebate> list) {
        if (list == null || list.isEmpty()) {
            return "无";
        }
        StringBuilder sb = new StringBuilder();
        for (com.cool.modules.policy.entity.util.Rebate item : list) {
            if (item == null) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("\n");
            }
            sb.append(formatQwRebateLine(item, item, item));
        }
        return sb.length() == 0 ? "无" : sb.toString();
    }

    private String formatChangedQwRebatesForFeishu(List<com.cool.modules.policy.entity.util.Rebate> oldList,
            List<com.cool.modules.policy.entity.util.Rebate> newList, boolean beforeSide) {
        StringBuilder sb = new StringBuilder();
        int maxSize = Math.max(oldList == null ? 0 : oldList.size(), newList == null ? 0 : newList.size());
        for (int i = 0; i < maxSize; i++) {
            com.cool.modules.policy.entity.util.Rebate oldItem = oldList != null && i < oldList.size() ? oldList.get(i) : null;
            com.cool.modules.policy.entity.util.Rebate newItem = newList != null && i < newList.size() ? newList.get(i) : null;
            if (Objects.equals(oldItem, newItem)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("\n");
            }
            sb.append(formatQwRebateLine(beforeSide ? oldItem : newItem, oldItem, newItem));
        }
        return sb.length() == 0 ? "无" : sb.toString();
    }

    private String formatQwRebateLine(com.cool.modules.policy.entity.util.Rebate item,
            com.cool.modules.policy.entity.util.Rebate oldItem,
            com.cool.modules.policy.entity.util.Rebate newItem) {
        if (item == null) {
            return "无";
        }
        String range = formatDateRange(item.getStartDate(), item.getEndDate());
        if ("?~?".equals(range)) {
            com.cool.modules.policy.entity.util.Rebate fallback = oldItem != null ? oldItem : newItem;
            range = fallback == null ? "?~?" : formatDateRange(fallback.getStartDate(), fallback.getEndDate());
        }
        return range + ": " + (item.getRebateNum() != null ? item.getRebateNum() : "?");
    }

    private String formatQwAdvance(List<com.cool.modules.policy.entity.util.AdvancePayment> list) {
        if (list == null || list.isEmpty()) {
            return "无";
        }
        java.time.format.DateTimeFormatter formatter = java.time.format.DateTimeFormatter.ofPattern("MM-dd");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            com.cool.modules.policy.entity.util.AdvancePayment item = list.get(i);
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

    private String formatQwAdvanceForFeishu(List<com.cool.modules.policy.entity.util.AdvancePayment> list) {
        if (list == null || list.isEmpty()) {
            return "无";
        }
        StringBuilder sb = new StringBuilder();
        for (com.cool.modules.policy.entity.util.AdvancePayment item : list) {
            if (item == null) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("\n");
            }
            sb.append(formatQwAdvanceLine(item, item, item));
        }
        return sb.length() == 0 ? "无" : sb.toString();
    }

    private String formatChangedQwAdvanceForFeishu(List<com.cool.modules.policy.entity.util.AdvancePayment> oldList,
            List<com.cool.modules.policy.entity.util.AdvancePayment> newList, boolean beforeSide) {
        StringBuilder sb = new StringBuilder();
        int maxSize = Math.max(oldList == null ? 0 : oldList.size(), newList == null ? 0 : newList.size());
        for (int i = 0; i < maxSize; i++) {
            com.cool.modules.policy.entity.util.AdvancePayment oldItem = oldList != null && i < oldList.size() ? oldList.get(i) : null;
            com.cool.modules.policy.entity.util.AdvancePayment newItem = newList != null && i < newList.size() ? newList.get(i) : null;
            if (Objects.equals(oldItem, newItem)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("\n");
            }
            sb.append(formatQwAdvanceLine(beforeSide ? oldItem : newItem, oldItem, newItem));
        }
        return sb.length() == 0 ? "无" : sb.toString();
    }

    private String formatQwAdvanceLine(com.cool.modules.policy.entity.util.AdvancePayment item,
            com.cool.modules.policy.entity.util.AdvancePayment oldItem,
            com.cool.modules.policy.entity.util.AdvancePayment newItem) {
        if (item == null) {
            return "无";
        }
        String range = formatDateRange(item.getStartDate(), item.getEndDate());
        if ("?~?".equals(range)) {
            com.cool.modules.policy.entity.util.AdvancePayment fallback = oldItem != null ? oldItem : newItem;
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
}
