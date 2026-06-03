package com.cool.modules.finance.service.impl;

import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.exception.CoolException;
import com.cool.core.publics.aliyun.AliyunOssUtil;
import com.cool.core.util.CoolSecurityUtil;
import com.cool.modules.base.service.sys.BaseSysDepartmentService;
import com.cool.modules.base.service.sys.BaseSysRoleService;
import com.cool.modules.base.service.sys.impl.BaseSysUserServiceImpl;
import com.cool.modules.finance.entity.FinancialRecordsEntity;
import com.cool.modules.finance.entity.PayGroupEntity;
import com.cool.modules.finance.mapper.FinancialRecordsMapper;
import com.cool.modules.finance.service.FinancialRecordsService;
import com.cool.modules.finance.service.PayGroupService;
import com.cool.modules.general.service.impl.GeneralServiceImpl;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;
import jakarta.annotation.Resource;
import jodd.util.StringUtil;
import lombok.AllArgsConstructor;
import lombok.Data;
import okhttp3.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 财务-财务记录
 */
@Service
public class FinancialRecordsServiceImpl extends BaseServiceImpl<FinancialRecordsMapper, FinancialRecordsEntity> implements FinancialRecordsService {

    private PayGroupService payGroupService;

    public FinancialRecordsServiceImpl(PayGroupService payGroupService) {
        this.payGroupService  = payGroupService;
    }

    @Override
    public Object page(cn.hutool.json.JSONObject params, Page<FinancialRecordsEntity> page, QueryWrapper query) {

        // ======================
        // 1. 构建查询条件
        // ======================
        String recordStatus = params.getStr("recordStatus");
        if (StringUtil.isNotBlank(recordStatus)) {
            query.eq(FinancialRecordsEntity::getRecordStatus, recordStatus);
        }

        String dataType = params.getStr("dataType");
        if (StringUtil.isNotBlank(dataType)) {
            query.eq(FinancialRecordsEntity::getDataType, dataType);
        }

        String classify = params.getStr("classify");
        if (StringUtil.isNotBlank(classify)) {
            query.eq(FinancialRecordsEntity::getClassify, classify);
        }

        String payeeAccountName = params.getStr("payeeAccountName");
        if (StringUtil.isNotBlank(payeeAccountName)) {
            query.like(FinancialRecordsEntity::getPayeeAccountName, payeeAccountName);
        }

        // ======================
        // 2. 分页查询主表
        // ======================
        Page<FinancialRecordsEntity> result = super.page(page, query);

        // ======================
        // 3. 查询集团映射表
        // ======================
        List<PayGroupEntity> groupList = payGroupService.list();

        // 构建 Map：打款单位 -> 集团
        Map<String, String> groupMap = groupList.stream()
                .filter(e -> StringUtil.isNotBlank(e.getPayCompany()))
                .collect(Collectors.toMap(
                        PayGroupEntity::getPayCompany,
                        PayGroupEntity::getGroupName,
                        (a, b) -> a
                ));

        // ======================
        // 4. 回填集团字段（核心）
        // ======================
        for (FinancialRecordsEntity record : result.getRecords()) {
            String payCompany = record.getPayeeAccountName();
            record.setGroupName(groupMap.getOrDefault(payCompany, null));
        }

        return result;
    }


    /* ================================================= 千问VL ================================================================= */

    /**
     * ⭐ 千问VL-识别财务数据
     */
    public FinancialRecordsEntity createByVl(JSONObject requestParams) {

        // 1️⃣ 参数校验（统一用 imageUrl）
        String localImageUrl = requestParams.getString("imageUrl");
        String imageUrl = requestParams.getString("imageUrl");
        if (imageUrl == null || imageUrl.isEmpty()) {
            throw new RuntimeException("imageUrl 不能为空");
        }

        // 2️⃣ 内网图片 → OSS 私有 → Signed URL
        if (isInnerImageUrl(imageUrl)) {
            try (InputStream in = downloadInnerImage(imageUrl)) {

                String suffix = imageUrl.substring(imageUrl.lastIndexOf("."));

                // ⭐ 生成 5 分钟有效的私有访问 URL
                imageUrl = AliyunOssUtil.uploadAndGetSignedUrl(in, suffix, 300);

            } catch (Exception e) {
                throw new RuntimeException("图片转 OSS 失败", e);
            }
        }

        // 3️⃣ 构建 VL 请求
        JSONObject body = new JSONObject();
        body.put("model", "qwen-vl-plus");
        body.put("enable_thinking", false);

        JSONObject imageContent = new JSONObject();
        imageContent.put("type", "image_url");
        imageContent.put("image_url", new JSONObject().fluentPut("url", imageUrl));

        JSONObject textContent = new JSONObject();
        textContent.put("type", "text");
        textContent.put(
                "text",
                "识别转账金额/收款银行/收款方姓名/交易时间，" +
                        "金额为数字，" +
                        "交易时间格式 yyyy-MM-dd HH:mm:ss，" +
                        "无具体时间用 00:00:00，" +
                        "只输出 JSON，不要解释"
        );

        JSONObject message = new JSONObject();
        message.put("role", "user");
        message.put("content", new Object[]{imageContent, textContent});

        body.put("messages", new Object[]{message});

        // 4️⃣ 调用千问 VL（缩短超时，防止拖垮服务）
        String result;
        try {
            OkHttpClient client = new OkHttpClient.Builder()
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .readTimeout(20, TimeUnit.SECONDS)
                    .writeTimeout(10, TimeUnit.SECONDS)
                    .build();

            Request request = new Request.Builder()
                    .url("https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions")
                    .post(RequestBody.create(
                            body.toJSONString(),
                            MediaType.parse("application/json")
                    ))
                    .addHeader("Authorization", "Bearer sk-4b5608eb707f4a78ac19396c35bb97e6")
                    .addHeader("Content-Type", "application/json")
                    .build();

            try (Response response = client.newCall(request).execute()) {
                if (!response.isSuccessful()) {
                    throw new RuntimeException("千问VL调用失败：" + response.code());
                }
                result = response.body().string();
            }

        } catch (Exception e) {
            throw new RuntimeException("调用千问VL异常", e);
        }

        // 5️⃣ 解析返回（基础保护）
        JSONObject resp = JSONObject.parseObject(result);
        if (resp.getJSONArray("choices") == null) {
            throw new RuntimeException("千问VL返回为空");
        }

        String content = resp
                .getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content");

        // 👉 你后面可以在这里做 JSON 清洗 + 落库

        // 5️⃣ JSON 清洗
        JSONObject aiJson = cleanAndParseJson(content);

        // 6️⃣ 构建实体
        FinancialRecordsEntity entity =
                buildEntityFromAiJson(aiJson, localImageUrl, requestParams);

        return entity;

        // 7️⃣ 入库
//        entity.save();
    }

    /* ================= 工具方法 ================= */

    public boolean isInnerImageUrl(String url) {
        return url.contains("127.0.0.1")
                || url.contains("localhost")
                || url.contains("172.")
                || url.contains("192.168.");
    }

    public InputStream downloadInnerImage(String imageUrl) {
        try {
            OkHttpClient client = new OkHttpClient.Builder()
                    .connectTimeout(5, TimeUnit.SECONDS)
                    .readTimeout(10, TimeUnit.SECONDS)
                    .build();

            Request request = new Request.Builder()
                    .url(imageUrl)
                    .get()
                    .build();

            Response response = client.newCall(request).execute();
            if (!response.isSuccessful()) {
                throw new RuntimeException("图片下载失败：" + response.code());
            }

            return response.body().byteStream();

        } catch (Exception e) {
            throw new RuntimeException("下载内网图片失败", e);
        }
    }

    private JSONObject cleanAndParseJson(String content) {
        if (content == null || content.isBlank()) {
            throw new RuntimeException("AI 返回内容为空");
        }

        // 1️⃣ 去掉 ```json ``` 包裹
        String jsonStr = content
                .replace("```json", "")
                .replace("```", "")
                .trim();

        // 2️⃣ 兜底：防止前后多余文本
        int start = jsonStr.indexOf("{");
        int end = jsonStr.lastIndexOf("}");
        if (start < 0 || end < 0 || end <= start) {
            throw new RuntimeException("无法识别 JSON 内容：" + jsonStr);
        }

        jsonStr = jsonStr.substring(start, end + 1);

        return JSONObject.parseObject(jsonStr);
    }

    private FinancialRecordsEntity buildEntityFromAiJson(
            JSONObject aiJson,
            String imageUrl,
            JSONObject requestParams
    ) {

        FinancialRecordsEntity entity = new FinancialRecordsEntity();

        // 数据类型
        entity.setDataType("二代");

        // 转账金额
        entity.setAmount(aiJson.getBigDecimal("转账金额"));

        // 交易时间
        String tradeTimeStr = aiJson.getString("交易时间");
        if (tradeTimeStr != null) {
            entity.setTradeTime(LocalDateTime.parse(
                    tradeTimeStr,
                    java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            ));
        }

        // 收款方 / 付款方
        entity.setPayeeAccountName(aiJson.getString("收款方姓名"));
//        entity.setPayerAccountName(aiJson.getString("付款方姓名"));

        // 银行
//        entity.setPayeeBank(aiJson.getString("收款银行"));

        // 电子回单号
//        entity.setReceiptNo(aiJson.getString("电子回单号"));

        // 备注
//        entity.setRemark(requestParams.getString("remark"));

        // 图片
        entity.setImgUrl(imageUrl);

        return entity;
    }


    /* ================================================= Excel识别 ================================================================= */


    /**
     * ⭐ Excel-识别财务数据（严格模式：不允许任何重复）
     */
    @Transactional(rollbackFor = Exception.class)
    public ExcelImportResult createByExcel(List<FinancialRecordsEntity> list) {
        if (list == null || list.isEmpty()) {
            return new ExcelImportResult(0, 0);
        }

        // ========================
        // 1️⃣ 校验 Excel 内部是否重复（仍然保留）
        // ========================
        Set<String> excelSet = new HashSet<>();
        for (FinancialRecordsEntity e : list) {
            String txnNo = e.getBankTransactionNumber();
            if (txnNo == null) {
                throw new CoolException("存在流水号为空的数据，无法导入");
            }
            if (!excelSet.add(txnNo)) {
                throw new CoolException("Excel 内存在重复流水号：" + txnNo);
            }
        }

        // ========================
        // 2️⃣ 查询数据库中已存在的流水号
        // ========================
        List<String> existsList = list(
                QueryWrapper.create()
                        .select(FinancialRecordsEntity::getBankTransactionNumber)
                        .in(
                                FinancialRecordsEntity::getBankTransactionNumber,
                                excelSet
                        )
        ).stream()
                .map(FinancialRecordsEntity::getBankTransactionNumber)
                .toList();

        Set<String> existsSet = new HashSet<>(existsList);

        // ========================
        // 3️⃣ 过滤掉数据库中已存在的
        // ========================
        List<FinancialRecordsEntity> insertList = list.stream()
                .filter(e -> !existsSet.contains(e.getBankTransactionNumber()))
                .toList();

        // ========================
        // 4️⃣ 批量入库
        // ========================
        if (!insertList.isEmpty()) {
            saveBatch(insertList);
        }

        int insertCount = insertList.size();
        int filteredCount = list.size() - insertCount;

        return new ExcelImportResult(insertCount, filteredCount);
    }

    /**
     * ⭐ 批量图片-识别财务数据
     */
    @Transactional(rollbackFor = Exception.class)
    public ExcelImportResult createByBatch(List<FinancialRecordsEntity> list) {
        if (list == null || list.isEmpty()) {
            return new ExcelImportResult(0, 0);
        }


        // ========================
        // 批量入库
        // ========================
        if (!list.isEmpty()) {
            saveBatch(list);
        }

        int insertCount = list.size();
        int filteredCount = list.size() - insertCount;

        return new ExcelImportResult(insertCount, filteredCount);
    }

    @Data
    @AllArgsConstructor
    public class ExcelImportResult {
        private int insertCount;
        private int duplicateCount;
    }







}