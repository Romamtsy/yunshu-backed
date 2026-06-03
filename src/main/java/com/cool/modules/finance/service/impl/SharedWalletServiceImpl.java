package com.cool.modules.finance.service.impl;

import cn.hutool.http.HttpUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.request.R;
import com.cool.modules.finance.dto.SharedWalletDto;
import com.cool.modules.finance.entity.SharedWalletEntity;
import com.cool.modules.finance.mapper.SharedWalletMapper;
import com.cool.modules.finance.service.SharedWalletService;
import com.cool.core.exception.CoolException;
import com.cool.modules.finance.service.util.SharedWalletPolicyResolver;
import com.cool.modules.general.entity.TokenEntity;
import com.cool.modules.general.service.TokenService;
import com.cool.modules.metadata.entity.MetadataInfoEntity;
import com.cool.modules.metadata.service.MetadataInfoService;
import com.cool.modules.policy.entity.PolicyEntity;
import com.cool.modules.policy.entity.util.Rebate;
import com.cool.modules.policy.service.PolicyService;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;
import io.micrometer.common.util.StringUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class SharedWalletServiceImpl extends BaseServiceImpl<SharedWalletMapper, SharedWalletEntity> implements SharedWalletService {

    @Resource
    private TokenService tokenService;
    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private SharedWalletMapper sharedWalletMapper;

    private static final OkHttpClient client = new OkHttpClient();


// --------------------------------------------------抖音接口------------------------------------------------------------------

    private static final Map<Long, String> WALLET_NAME_MAPPING = Map.of(
            7360535991662543138L, "杭州三达德科技有限公司共享钱包",
            7360535991662559522L, "浙江苏胡网络科技有限公司",
            7453452019308314934L, "杭州三达德科技有限公司子钱包",
            7529168888338006299L, "长春金蓓高食品有限公司"
    );

    /**
     * 平台与端口的合法映射关系
     */
    private static final Map<String, List<String>> PLATFORM_PORT_MAP = Map.of(
            "抖音", List.of("QIANCHUAN", "LOCAL", "AD"),
            "小红书", List.of("小红书")
    );

    // ======================
    // 通用 API 请求方法
    // ======================
    private JSONObject requestOceanApi(String baseUrl, JSONObject params) {

        StringBuilder url = new StringBuilder(baseUrl).append("?");

        params.forEach((k, v) -> {
            try {
                String val = (v instanceof String) ? (String) v : JSON.toJSONString(v);
                url.append(k).append("=")
                        .append(URLEncoder.encode(val, StandardCharsets.UTF_8))
                        .append("&");
            } catch (Exception ignored) {}
        });

        String apiUrl = url.substring(0, url.length() - 1);
        log.info("🌍 请求 URL: {}", apiUrl);

        try {
            String token = tokenService.list(
                    QueryWrapper.create().eq(TokenEntity::getTokenType, "ad")
            ).get(0).getAccessToken();

            Request req = new Request.Builder()
                    .url(apiUrl)
                    .addHeader("Access-Token", token)
                    .get()
                    .build();

            try (Response resp = client.newCall(req).execute()) {

                if (!resp.isSuccessful()) {
                    log.error("❌ API 调用失败: {}", resp.code());
                    return null;
                }

                String body = resp.body().string();
                log.info("📥 响应: {}", body);

                return JSON.parseObject(body);
            }

        } catch (Exception e) {
            log.error("❌ API 异常: {}", e.getMessage());
            return null;
        }
    }

    // ======================
    // V3 共享钱包（cg_transfer/wallet/transfer/list）
    // ======================
    public List<SharedWalletEntity> fetchSharedWalletRecords(String begin, String end) {

        String baseUrl = "https://api.oceanengine.com/open_api/v3.0/cg_transfer/wallet/transfer/list/";

        List<Long> WALLET_IDS = Arrays.asList(
                7360535991662543138L,
                7360535991662559522L,
                7453452019308314934L,
                7529168888338006299L
        );

        List<SharedWalletEntity> result = new ArrayList<>();
        int page = 1;

        while (true) {

            JSONObject p = new JSONObject();
            p.put("account_id", 1692012110063629L);
            p.put("account_type", "AGENT");
            begin = begin.toString() + " 00:00:00";
            end = end.toString() + " 23:59:59";
            p.put("query_begin_time", begin);
            p.put("query_end_time", end);
            p.put("biz_request_no", UUID.randomUUID().toString());
            p.put("query_wallet_id_list", WALLET_IDS);

            JSONObject pageInfo = new JSONObject();
            pageInfo.put("page_size", 100);
            pageInfo.put("page_num", page);
            p.put("page_info", pageInfo);

            JSONObject resp = requestOceanApi(baseUrl, p);

            if (resp == null || resp.getIntValue("code") != 0)
                break;

            JSONArray arr = resp.getJSONObject("data").getJSONArray("record_list");
            if (arr == null || arr.isEmpty()) break;

            for (int i = 0; i < arr.size(); i++)
                result.add(convertV3(arr.getJSONObject(i)));

            page++;
        }

        return result;
    }

    private SharedWalletEntity convertV3(JSONObject r) {

        JSONObject cap = r.getJSONArray("transfer_capital_record_list").getJSONObject(0);

        SharedWalletEntity e = new SharedWalletEntity();

        e.setPlatform(cap.getString("platform"));
        e.setDateKey(r.getString("transfer_target_create_time"));
        e.setTransferTargetSerial(r.getString("transfer_target_serial"));

        Long remitterId = r.getLong("remitter_id");
        Long payeeId = r.getLong("payee_id");

        e.setAccountId(String.valueOf(remitterId));
        e.setAccountName(WALLET_NAME_MAPPING.getOrDefault(remitterId, "未知账户(" + remitterId + ")"));
        e.setReceivingAccountId(String.valueOf(payeeId));
        e.setReceivingAccount(WALLET_NAME_MAPPING.getOrDefault(payeeId, "未知账户(" + payeeId + ")"));

        e.setPaymentType(payeeId.equals(7360535991662543138L) ? "减款" : "加款");
        e.setRecharge(cap.getDouble("transfer_amount") / 100);

        return e;
    }

    // ======================
    // V2 代理商转账记录（agent/transfer/transaction_record）
    // ======================
    public List<SharedWalletEntity> fetchAgentTransferRecords() {

        String baseUrl = "https://api.oceanengine.com/open_api/2/agent/transfer/transaction_record/";

        List<String> TYPES = Arrays.asList("ADD_MONEY", "REFUND_MONEY");

        List<SharedWalletEntity> result = new ArrayList<>();

        for (String type : TYPES)
            result.addAll(fetchAgentTransferRecordsByType(baseUrl, type));

        result.sort(Comparator.comparing(SharedWalletEntity::getDateKey).reversed());

        return result;
    }

    private List<SharedWalletEntity> fetchAgentTransferRecordsByType(String baseUrl, String type) {

        List<SharedWalletEntity> list = new ArrayList<>();
        int page = 1;

        while (true) {

            JSONObject p = new JSONObject();
            p.put("agent_id", 1692012110063629L);
            p.put("start_date", "2025-07-01");
            p.put("end_date", LocalDate.now().toString());
            p.put("filtering", Map.of("transfer_type", type));
            p.put("page", page);
            p.put("page_size", 10);

            JSONObject resp = requestOceanApi(baseUrl, p);

            if (resp == null || resp.getIntValue("code") != 0) break;

            JSONObject data = resp.getJSONObject("data");
            JSONArray arr = data.getJSONArray("records");
            if (arr == null || arr.isEmpty()) break;

            for (int i = 0; i < arr.size(); i++)
                list.add(convertV2(arr.getJSONObject(i)));

            int totalPage = data.getJSONObject("page_info").getIntValue("total_page");
            if (page >= totalPage) break;

            page++;
        }

        return list;
    }

    private SharedWalletEntity convertV2(JSONObject r) {

        SharedWalletEntity e = new SharedWalletEntity();

        e.setDateKey(r.getString("modify_time"));
        e.setTransferTargetSerial(r.getString("transfer_order_serial")); // v2 无编号，随机生成

        e.setAccountName(r.getString("remitter_name"));
        e.setAccountId(String.valueOf(r.getLong("remitter")));

        e.setReceivingAccount(r.getString("payee_name"));
        e.setReceivingAccountId(String.valueOf(r.getLong("payee")));

        e.setPaymentType(r.getString("transfer_type").equals("ADD_MONEY") ? "加款" : "退款");
        e.setRecharge(r.getDouble("cash"));
        e.setPlatform(r.getString("platform"));
        e.setAdvertiserName(r.getString("remitter_customer_name"));
        e.setPayeeCustomerName(r.getString("payee_customer_name"));

        return e;
    }

    // ======================
    // ⭐统一同步方法（同时同步 v2 + v3）
    // ======================
    @Override
    public void syncAllWalletRecords() {

        List<SharedWalletEntity> exists = list();
        Set<String> existsSerial = exists.stream()
                .map(SharedWalletEntity::getTransferTargetSerial)
                .collect(Collectors.toSet());

        List<SharedWalletEntity> all = new ArrayList<>();

        // v3 API
        all.addAll(fetchSharedWalletRecords("2025-07-01", LocalDate.now().toString()));

        // v2 API
        all.addAll(fetchAgentTransferRecords());

        // 去重
        List<SharedWalletEntity> insertList = all.stream()
                .filter(e -> !existsSerial.contains(e.getTransferTargetSerial()))
                .collect(Collectors.toList());


        if (!insertList.isEmpty()) {
            sharedWalletMapper.insertBatch(insertList);
        }

        log.info("🎉 同步完成，本次新增 {} 条记录", insertList.size());
    }

// -------------------------------------小红书接口----------------------------------------------------

    @Transactional
    @Override
    public R importXhsWallet() {

        String endDate = LocalDate.now().toString();
        String startDate = LocalDate.now().minusDays(6).toString();
//        String startDate = "2024-11-01";


        log.info("🚀 [小红书共享钱包-新接口] 开始同步，时间 {} ~ {}", startDate, endDate);

        // 1. 读取 Cookie（和 getTargetDetailList 的 token 用法一致）
        TokenEntity token = tokenService.list(
                QueryWrapper.create()
                        .eq(TokenEntity::getTokenType, "ads-partner-sid")
        ).stream().findFirst().orElse(null);

        if (token == null) {
            return R.error("❌ 未找到 xhs-access-token-partner");
        }

        String cookie = "ads-partner-sid=" + token.getAccessToken();

        OkHttpClient client = new OkHttpClient.Builder()
                .build();

        int page = 1;
        int pageSize = 500;

        List<SharedWalletEntity> allList = new ArrayList<>();

        while (true) {

            String url = String.format(
                    "https://partner.xiaohongshu.com/api/partner/finance/walletTradeDetail" +
                            "?page=%d&pageSize=%d&startTime=%s&endTime=%s&tradeType=1&type=0&accountTypes=0,1,6",
                    page, pageSize, startDate, endDate
            );

            Request request = new Request.Builder()
                    .url(url)
                    .get()
                    .addHeader("Cookie", cookie)
                    .addHeader("Accept", "application/json")
                    .addHeader("User-Agent", "Mozilla/5.0")
                    .build();

            try (Response response = client.newCall(request).execute()) {

                if (!response.isSuccessful()) {
                    log.error("❌ 请求失败 page={}, code={}", page, response.code());
                    break;
                }

                String result = response.body().string();
                JSONObject json = JSON.parseObject(result);

                JSONArray list = json
                        .getJSONObject("data")
                        .getJSONArray("details");

                if (list == null || list.isEmpty()) {
                    log.info("✔ 第 {} 页无数据，结束分页", page);
                    break;
                }

                // 2. 参照 getTargetDetailList：逐条转换
                for (int i = 0; i < list.size(); i++) {
                    JSONObject item = list.getJSONObject(i);

                    SharedWalletEntity entity = convertWallet(item);
                    if (entity != null) {
                        allList.add(entity);
                    }
                }

                log.info("✔ 第 {} 页处理完成，累计 {} 条", page, allList.size());
                page++;
            } catch (Exception e) {
                log.error("❌ 请求异常 page={}", page, e);
                break;
            }
        }

        if (allList.isEmpty()) {
            return R.ok("未获取到共享钱包数据");
        }

        List<SharedWalletEntity> exists = list(
                QueryWrapper.create().eq(SharedWalletEntity::getPlatform,"小红书")
        );
        Set<String> existsSerial = exists.stream()
                .map(SharedWalletEntity::getTransferTargetSerial)
                .collect(Collectors.toSet());

        // 去重
        List<SharedWalletEntity> insertList = allList.stream()
                .filter(e -> !existsSerial.contains(e.getTransferTargetSerial()))
                .collect(Collectors.toList());

        if (!insertList.isEmpty()) {
            sharedWalletMapper.insertBatch(insertList);
        }

        log.info("🎉 [小红书共享钱包-新接口] 同步完成，共 {} 条", allList.size());
        return R.ok("同步成功：" + allList.size());
    }

    private SharedWalletEntity convertWallet(JSONObject item) {

        SharedWalletEntity entity = new SharedWalletEntity();

        // 平台
        entity.setPlatform("小红书");

        // 转账编号（唯一流水号）
        entity.setTransferTargetSerial(item.getString("tradeNo"));

        // 时间：毫秒时间戳 → yyyy-MM-dd
        Long tradeTime = item.getLong("tradeTime");
        if (tradeTime != null) {
            LocalDate date = Instant.ofEpochMilli(tradeTime)
                    .atZone(ZoneId.systemDefault())
                    .toLocalDate();
            entity.setDateKey(date.toString());
        }

        // 转出主体 / 账户
        entity.setAdvertiserName(item.getString("accountName"));
        entity.setAccountName(item.getString("targetAccountName"));
        entity.setAccountId(item.getString("targetVirtualSellerId"));

        // 收款账户
        entity.setReceivingAccount(item.getString("targetAccountName"));
        entity.setReceivingAccountId(item.getString("targetVirtualSellerId"));

        // 款项类型 (统一映射为加款/退款，适配报表 SQL 逻辑)
        Double amount = item.getDouble("amount");
        if (amount != null && amount < 0) {
            entity.setPaymentType("退款");
            entity.setRecharge(Math.abs(amount));
        } else {
            entity.setPaymentType("加款");
            entity.setRecharge(amount != null ? amount : 0.0);
        }

        return entity;
    }


    // ------------------------------------- 垫款接口 ----------------------------------------------------

    @Autowired
    private SharedWalletPolicyResolver policyResolver;


    @Override
    public Page<SharedWalletDto> arrearsDetailReports(
            Page<SharedWalletDto> page,
            String platform,
            String port,
            String customerName,
            String groupName,
            String startDate,
            String endDate
    ) {
        // ===== 0️⃣ 联动校验 =====
        validatePlatformPort(platform, port);

        // ===== 1️⃣ 构造数据库 platform 列的过滤列表 =====
        // port 精确匹配（如 QIANCHUAN），platform 映射为一组值（如 抖音 -> QIANCHUAN,LOCAL,AD）
        List<String> platformFilter = buildPlatformFilter(platform, port);

        // 政策表 account_type 口径：优先用 port，其次用 platformFilter 第一个
        String accountTypeCn = null;
        if (StringUtils.isNotBlank(port)) {
            accountTypeCn = toPolicyAccountType(port);
        } else if (platformFilter != null && !platformFilter.isEmpty()) {
            accountTypeCn = toPolicyAccountType(platformFilter.get(0));
        }

        // 集团打款平台（和 fin_pay_group / fin_record 用）
        String platformCn = null;
        if (StringUtils.isNotBlank(platform)) {
            platformCn = platform; // 前端已经传的中文：抖音 / 小红书
        } else if (StringUtils.isNotBlank(port)) {
            platformCn = toPayPlatform(port);
        }

        // ===== 2️⃣ 时间兜底（COUNT / LIST 必须一致）=====
        if (StringUtils.isBlank(startDate)) {
            startDate = "2025-01-01";
        }
        if (StringUtils.isBlank(endDate)) {
            endDate = LocalDate.now().toString();
        }

        // ===== 3️⃣ COUNT（⚠ 必须是「同口径 COUNT SQL」）=====
        long total = sharedWalletMapper.countSharedWalletLedgerList(
                platformFilter,
                accountTypeCn,
                customerName,
                groupName,
                startDate,
                endDate
        );

        if (total == 0) {
            Page<SharedWalletDto> empty = new Page<>();
            empty.setPageNumber(page.getPageNumber());
            empty.setPageSize(page.getPageSize());
            empty.setTotalRow(0);
            empty.setRecords(Collections.emptyList());
            return empty;
        }

        // ===== 4️⃣ 分页参数 =====
        long pageNumber = page.getPageNumber();
        long pageSize   = page.getPageSize() > 0 ? page.getPageSize() : 20;

        long offset = (pageNumber - 1) * pageSize;
        long limit  = pageSize;

        // ===== 5️⃣ 查明细（List，不再是 Page）=====
        List<Map<String, Object>> rows =
                sharedWalletMapper.selectSharedWalletLedgerList(
                        platformFilter,
                        accountTypeCn,
                        platformCn,
                        customerName,
                        groupName,
                        startDate,
                        endDate,
                        offset,
                        limit
                );

        // ===== 6️⃣ DTO 映射 =====
        List<SharedWalletDto> list = rows.stream()
                .map(this::buildOne)
                .toList();

        // ===== 7️⃣ 组装 Page =====
        Page<SharedWalletDto> result = new Page<>();
        result.setPageNumber(pageNumber);
        result.setPageSize(pageSize);
        result.setTotalRow(total);
        result.setRecords(list);

        return result;
    }

    @Override
    public List<SharedWalletDto> listLedger(
            String platform,
            String startDate,
            String endDate
    ) {

        String accountTypeCn = toPolicyAccountType(platform);

        List<Map<String, Object>> rows =
                sharedWalletMapper.selectSharedWalletLedger(
                        platform,
                        accountTypeCn,
                        startDate,
                        endDate
                );

        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }

        List<SharedWalletDto> result = new ArrayList<>(rows.size());
        for (Map<String, Object> r : rows) {
            result.add(buildOne(r));
        }
        return result;
    }

    /* =========================
     * 单条映射（对齐最新 SQL 列别名）
     * ========================= */
    private SharedWalletDto buildOne(Map<String, Object> r) {

        SharedWalletDto dto = new SharedWalletDto();

        // ===== 时间 =====
        String dateKey = str(r, "dateKey");
        dto.setDateKey(dateKey);

        // SQL 已经给了 yMonth，就优先用；没有再兜底截取
        String yMonth = str(r, "yMonth");
        if (StringUtils.isNotBlank(yMonth)) {
            dto.setYMonth(yMonth);
        } else {
            dto.setYMonth(dateKey != null && dateKey.length() >= 7 ? dateKey.substring(0, 7) : null);
        }

        // ===== 账户 / 客户 =====
        dto.setAccountName(str(r, "accountName"));
        dto.setAccountId(str(r, "accountId"));
        dto.setCustomerName(str(r, "customerName"));

        // ===== 端口 & 平台（数据库存的是 QIANCHUAN/LOCAL/AD/小红书）=====
        String dbPlatform = str(r, "platform");
        dto.setPort(toPolicyAccountType(dbPlatform));   // QIANCHUAN -> 千川
        dto.setPlatform(toPayPlatform(dbPlatform));      // QIANCHUAN -> 抖音

        // ===== 金额（对齐 SQL：totalRecharge/electronicRecharge/electronicRefund/actualRecharge）=====
        BigDecimal totalRecharge      = bd(r, "totalRecharge");
        BigDecimal electronicRecharge = bd(r, "electronicRecharge");
        BigDecimal electronicRefund   = bd(r, "electronicRefund");
        BigDecimal actualRecharge     = bd(r, "actualRecharge");

        dto.setTotalRecharge(totalRecharge);
        dto.setElectronicRecharge(electronicRecharge);
        dto.setElectronicRefund(electronicRefund);
        dto.setActualRecharge(actualRecharge);

        // ===== 组织 / 政策字段（对齐 SQL：settlementType/groupName/businessUser）=====
        dto.setSettlementType(str(r, "settlementType"));
        dto.setGroupName(str(r, "groupName"));
        dto.setBusinessUser(str(r, "businessUser"));

        // ===== 打款（日汇总）（对齐 SQL：payAmount；payCompany 你这版 SQL 没有则为 null）=====
        dto.setPayCompany(str(r, "groupName"));
        dto.setPayAmount(bd(r, "payAmount"));

        // ===== 政策计算（真正生效）=====
        // 使用三元运算符确保参数不为 null，防止进入 resolver 后触发 NPE
        BigDecimal rebateRate = policyResolver.resolveRate(
                dto.getCustomerName() != null ? dto.getCustomerName() : "",
                dto.getSettlementType() != null ? dto.getSettlementType() : "",
                str(r, "nowRebateA"),
                str(r, "nowRebateB"),
                str(r, "nowRebate")
        );
        if (rebateRate == null) {
            rebateRate = BigDecimal.ZERO;
        }

        // rebateInfo：建议存“最终生效的比例”，避免前端误解
        dto.setRebateInfo(rebateRate.stripTrailingZeros().toPlainString());

        // 应收/垫付：按你现有逻辑 = 实际充值 * 返点；垫付 = 应收 - 实际充值
        BigDecimal receivable = actualRecharge.multiply(rebateRate);
        dto.setReceivableAmount(receivable);
        dto.setAdvanceRebate(receivable.subtract(actualRecharge));

        return dto;
    }


    /* =========================
     * 工具方法
     * ========================= */

    private String toPolicyAccountType(String platform) {
        if (platform == null) {
            return null;
        }
        return switch (platform.toUpperCase()) {
            case "QIANCHUAN" -> "千川";
            case "LOCAL"    -> "本地推";
            case "AD"       -> "AD";
            default         -> platform;
        };
    }

    private String toPayPlatform(String platform) {
        if (platform == null) {
            return null;
        }
        return switch (platform.toUpperCase()) {
            case "QIANCHUAN", "LOCAL", "AD" -> "抖音";
            case "XHS", "小红书"             -> "小红书";
            default                         -> platform;
        };
    }

    /**
     * 根据前端传入的 platform（抖音/小红书）和 port（QIANCHUAN 等），
     * 构造数据库 sw.platform 列的 IN 过滤列表。
     */
    private List<String> buildPlatformFilter(String platform, String port) {
        // 1. 如果指定了端口，直接按端口查
        if (StringUtils.isNotBlank(port)) {
            return List.of(port);
        }
        // 2. 如果没指定端口但指定了平台，按平台映射
        if (StringUtils.isNotBlank(platform)) {
            return PLATFORM_PORT_MAP.getOrDefault(platform, List.of(platform));
        }
        return null;
    }

    /**
     * 校验平台与端口的合法性
     */
    private void validatePlatformPort(String platform, String port) {
        if (StringUtils.isNotBlank(platform) && StringUtils.isNotBlank(port)) {
            List<String> validPorts = PLATFORM_PORT_MAP.get(platform);
            if (validPorts != null && !validPorts.contains(port.toUpperCase())) {
                throw new CoolException("平台与端口不匹配：[" + platform + "] 平台下不包含 [" + port + "] 端口");
            }
        }
    }


    private String str(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v == null ? null : v.toString();
    }

    private BigDecimal bd(Map<String, Object> m, String k) {
        Object v = m.get(k);
        if (v == null) {
            return BigDecimal.ZERO;
        }
        if (v instanceof BigDecimal) {
            return (BigDecimal) v;
        }
        return new BigDecimal(v.toString());
    }

}
