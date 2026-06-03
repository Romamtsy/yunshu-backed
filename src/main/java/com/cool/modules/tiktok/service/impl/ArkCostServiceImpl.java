package com.cool.modules.tiktok.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.DateUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.poi.excel.ExcelReader;
import cn.hutool.poi.excel.ExcelUtil;
import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.tiktok.entity.ArkCostEntity;
import com.cool.modules.tiktok.mapper.ArkCostMapper;
import com.cool.modules.tiktok.service.ArkCostService;
import com.microsoft.playwright.*;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.util.Arrays;
import java.util.Date;
import java.util.List;

/**
 * 巨量方舟消耗明细数据
 */
@Service
public class ArkCostServiceImpl extends BaseServiceImpl<ArkCostMapper, ArkCostEntity> implements ArkCostService {

    // ========== 核心账号与全局配置区 ==========
    private static final String LOGIN_EMAIL = "lei.wang@sddtech.cn";
    private static final String LOGIN_PASSWORD = "Qyjq0700"; // 🔴 请务必修改为真实密码
    private static final String USER_NAME_FIXED = "lei.wang";

    private static final String LOGIN_URL = "https://agent.oceanengine.com/login";
    private static final String TARGET_URL = "https://agent.oceanengine.com/admin/bi-agent/dashboard/view/8lyLwK866wHhCLoX3JBPHg%3D%3D";
    private static final String API_URL = "https://aeolus.bytedance.com/aeolus/vqs/openApi/v2/vizQuery/download";

    @Override
    public void syncArkCostData() {
        System.out.println("============================================================");
        System.out.println("🌟 启动巨量方舟自动化下载系统 (Java 全内存版)");
        System.out.println("============================================================");

        // 1. 启动无头浏览器嗅探 Token
        SniffedToken tokenInfo = runHeadlessSniffer();
        if (tokenInfo.authToken == null) {
            throw new RuntimeException("自愈失败：无头嗅探未能捕获到核心数据包 (Token)，程序退出。");
        }

        // 2. 构建下载报表的 Request Body (动态 T-1 日期)
        String payload = buildPayload();

        // 3. 请求 API 并将 Excel 内存流解析入库
        downloadAndSave(tokenInfo, payload);
    }

    /**
     * 模块1：无头静默嗅探获取最新凭证
     */
    private SniffedToken runHeadlessSniffer() {
        SniffedToken tokenInfo = new SniffedToken();
        System.out.println("🚀 启动[模块1]：无头静默嗅探获取最新凭证...");

        try (Playwright playwright = Playwright.create()) {
            Browser browser = playwright.chromium().launch(new BrowserType.LaunchOptions()
                    .setHeadless(true) // 🔴 如果一直卡登录超时，将此处改为 false，看一眼是否弹了滑块
                    .setArgs(Arrays.asList("--disable-blink-features=AutomationControlled", "--disable-infobars", "--no-sandbox")));

            BrowserContext context = browser.newContext(new Browser.NewContextOptions().setViewportSize(1920, 1080));
            context.addInitScript("Object.defineProperty(navigator, 'webdriver', {get: () => undefined})");
            Page page = context.newPage();

            System.out.println("📝 正在后台静默访问登录页面...");
            page.navigate(LOGIN_URL);
            page.waitForTimeout(2000);

            try {
                page.locator("input[placeholder*='邮箱']").fill(LOGIN_EMAIL);
                page.waitForTimeout(500);
                page.locator("input[type='password']").fill(LOGIN_PASSWORD);
                page.waitForTimeout(500);
                page.locator(".account-center-agreement-check").click();
                page.waitForTimeout(500);
                page.locator(".account-center-submit button").click();
                System.out.println("👉 账号密码已在后台提交！");
            } catch (Exception e) {
                System.out.println("⚠️ 登录元素填写失败，可能页面结构变更或已存在登录态。");
            }

            // 拦截请求提取 Token
            page.onRequest(request -> {
                String openApiToken = request.headers().get("open-api-token");
                if (openApiToken != null && tokenInfo.authToken == null) {
                    tokenInfo.authToken = openApiToken;
                    tokenInfo.externalHeader = request.headers().getOrDefault("external-header", "");
                    System.out.println("🎯 漂亮！瞬间捕获到最新 Token！");
                }
            });

            // 等待页面跳转至看板
            long startTime = System.currentTimeMillis();
            long maxWaitTime = 60000; // 60秒超时
            boolean loginSuccess = false;

            while (System.currentTimeMillis() - startTime < maxWaitTime) {
                page.waitForTimeout(2000);
                if (!page.url().contains("/login") && !page.url().equals(LOGIN_URL)) {
                    System.out.println("\n✅ 登录成功！后台跳转至目标报表...");
                    loginSuccess = true;
                    break;
                }
            }

            if (!loginSuccess) {
                System.out.println("\n❌ 登录超时！可能遭遇滑块验证或密码错误。");
                return tokenInfo;
            }

            System.out.println("🚀 飞奔至看板，静静等待数据包...");
            page.navigate(TARGET_URL);

            // 等待 Token 抓取，最多等 15 秒
            for (int i = 0; i < 15; i++) {
                page.waitForTimeout(1000);
                if (tokenInfo.authToken != null) {
                    break;
                }
            }

            // 提取 Cookie 里的 ttwid
            if (tokenInfo.authToken != null) {
                for (var cookie : context.cookies()) {
                    if ("ttwid".equals(cookie.name)) {
                        tokenInfo.ttwid = cookie.value;
                        break;
                    }
                }
                System.out.println("🎉 无头模式嗅探成功！");
            }
        } catch (Exception e) {
            System.err.println("❌ 嗅探模块发生异常: " + e.getMessage());
            e.printStackTrace();
        }
        return tokenInfo;
    }

    /**
     * 模块2：直接请求巨量方舟并在内存中解析文件流落库
     */
    private void downloadAndSave(SniffedToken token, String payload) {
        System.out.println("\n============================================================");
        System.out.println("⬇️ 启动[模块2]：请求巨量方舟下载报表数据...");
        System.out.println("============================================================");

        String cookieStr = String.format("aeolus_gray_appid=1002347; localeId=zh_CN; aeolus_gray_env=aeolus-online; ttwid=%s; aeolus_gray_route=external; aeolus_gray_user=%s", token.ttwid, USER_NAME_FIXED);

        try (HttpResponse response = HttpRequest.post(API_URL)
                .header("App-Id", "1002347")
                .header("External-Header", token.externalHeader)
                .header("Open-Api-Token", token.authToken)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/plain, */*")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                .header("Origin", "https://aeolus.bytedance.com")
                .header("Referer", "https://aeolus.bytedance.com/aeolus-open/")
                .header("Cookie", cookieStr)
                .header("Connection", "close")
                .body(payload)
                .timeout(120000) // 考虑到下载大文件，超时给足 2 分钟
                .execute()) {

            if (response.isOk() && !response.header("Content-Type").contains("application/json")) {
                System.out.println("✅ 数据流下载成功！开始内存解析...");

                // 🔴 核心魔法：直接从 Response 拿 InputStream，不存盘直接给 Hutool 解析
                InputStream inputStream = response.bodyStream();
                ExcelReader reader = ExcelUtil.getReader(inputStream);

                // 将 Excel 表头映射到 ArkCostEntity 属性
                reader.addHeaderAlias("日期", "pDate");
                reader.addHeaderAlias("代理商名称", "agentName");
                reader.addHeaderAlias("代理商 ID", "agentId");
                reader.addHeaderAlias("代理商账户 ID", "agentAccount");
                reader.addHeaderAlias("客户名称", "customerName");
                reader.addHeaderAlias("广告主 id", "advertiserId");
                reader.addHeaderAlias("账户类型", "accountType");
                reader.addHeaderAlias("系统计算标签", "systemTag");
                reader.addHeaderAlias("预结算标签", "preSettlementTag");
                reader.addHeaderAlias("报备标签", "reportTag");
                reader.addHeaderAlias("综合报备标签", "comprehensiveReportTag");
                reader.addHeaderAlias("特殊报备记录", "specialReportRecord");
                reader.addHeaderAlias("一级行业", "firstIndustry");
                reader.addHeaderAlias("二级行业", "secondIndustry");
                reader.addHeaderAlias("代理商优化师姓名", "optimizerName");
                reader.addHeaderAlias("代理商优化师 id", "optimizerId");
                reader.addHeaderAlias("总消耗", "totalCost");

                List<ArkCostEntity> list = reader.readAll(ArkCostEntity.class);
                System.out.println("📊 解析完毕，共提取数据: " + list.size() + " 条");

                if (CollUtil.isNotEmpty(list)) {
                    // 【防重机制】：提取本批次数据的所有日期，先删除库中旧数据，再重新插入
                    List<String> dates = list.stream().map(ArkCostEntity::getPDate).distinct().toList();
                    System.out.println("🧹 正在清理数据库中以下日期的旧数据以防重复: " + dates);
                    this.remove(QueryWrapper.create().in(ArkCostEntity::getPDate, dates));

                    System.out.println("💾 正在执行 MyBatis-Flex 批量入库...");
                    this.saveBatch(list);
                    System.out.println("🎉 所有数据成功落库！流程完美结束。");
                }
            } else {
                String errorMsg = response.body();
                if (errorMsg.contains("401") || errorMsg.contains("Expired") || errorMsg.contains("Token")) {
                    System.out.println("⚠️ 凭证失效，巨量引擎拒绝了请求！");
                } else {
                    System.out.println("❌ 发生未知业务报错：" + errorMsg);
                }
            }
        } catch (Exception e) {
            System.err.println("❌ HTTP 请求或解析异常: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * 构建巨量的 Request Payload，动态拉取近 7 天的数据 (T-7 至 T-1)
     */
    private String buildPayload() {
        Date now = new Date();
        // 动态 T-7 (7天前作为起始日期)
        String startDate = DateUtil.format(DateUtil.offsetDay(now, -7), "yyyy-MM-dd");
        // 动态 T-1 (昨天作为结束日期)
        String endDate = DateUtil.format(DateUtil.offsetDay(now, -1), "yyyy-MM-dd");
        String timestamp = DateUtil.format(now, "yyyy-MM-dd HH-mm-ss");

        System.out.println("📅 每日跑批：动态构建完整 Payload，拉取近7天数据进行覆盖：" + startDate + " 至 " + endDate);

        // 100% 完整无省略的 JSON (必须严格保持原样)
        String jsonTemplate = """
            {
              "downloadConfig": {
                "limit": 100000, "type": "all", "fileFormat": "xlsx", "encoding": "UTF-8",
                "disableScientificNotation": true, "reportName": "账户标签明细-[TIMESTAMP].xlsx",
                "downloadOrderList": [], "downloadType": "default", "enableHiddenFields": false, "keepDataFormat": false
              },
              "version": 4,
              "metaData": {"appId": 1002347},
              "reportId": 121848,
              "dataSourceId": 240,
              "query": {
                "dataSetId": 1648374, "dataSetIdList": [1648374], "fabricBlendingModelInfo": {},
                "transform": {"type": "table"},
                "groupByIdList": [
                  "time_8_1_1700027635351", "1700027635379", "1700027635376", "1700027635374", "1700027635395",
                  "1700027635361", "1700027635877", "1700050313795", "1700052500442", "1700027635666", 
                  "10000016871948", "1700027635858", "1700027635626", "1700027635630", "1700027635511", "1700027635509"
                ],
                "selectIdList": ["sum_1700027635586"],
                "fillDateTimeList": [], "followFilterRangeList": [],
                "locations": {
                  "dimensions": [
                    "time_8_1_1700027635351", "1700027635379", "1700027635376", "1700027635374", "1700027635395",
                    "1700027635361", "1700027635877", "1700050313795", "1700052500442", "1700027635666", 
                    "10000016871948", "1700027635858", "1700027635626", "1700027635630", "1700027635511", "1700027635509"
                  ],
                  "rows": [], "columns": [], "tooltips": []
                },
                "dimMetList": [
                  {
                    "id": "time_8_1_1700027635351", "originId": "1700027635351", "dimMetId": 1700027635351, "uniqueId": 3226075798895378,
                    "name": "日期", "expr": "p_date", "fullExpr": "p_date", "roleType": 0, "scope": 0, "dataType": "date", "isRaw": false,
                    "mapKey": null, "aggregation": {"timeGranularityNum": 1, "timeGranularityType": 8}, "sourceType": "aggr",
                    "persisted": false, "ownerEmailPrefix": "lixiaodong.admin", "dataSetId": 1648374
                  },
                  {
                    "id": "sum_1700027635586", "originId": "1700027635586", "dimMetId": 1700027635586, "uniqueId": 3352058279897183,
                    "name": "总消耗", "expr": "`performance_cost`", "fullExpr": "`performance_cost`", "roleType": 1, "scope": 0,
                    "dataType": "float", "isRaw": false, "mapKey": null, "aggregation": {"exprAggr": "sum("}, "sourceType": "aggr",
                    "persisted": false, "ownerEmailPrefix": "lixiaodong.admin", "dataSetId": 1648374
                  }
                ],
                "whereList": [
                  {
                    "name": "日期分区", "id": "1700027635351", "preRelation": "and", "uniqueId": 260319100156013,
                    "op": "between", "val": ["[START_DATE]", "[END_DATE]"],
                    "valOption": {"datetimeUnit": "day", "anchorOffset": 0, "hourSharp": true, "startDate": "[START_DATE]", "endDate": "[END_DATE]"},
                    "option": {"isReportFilter": false, "isWhereInAggr": false, "dateMode": "absolute"}
                  },
                  {
                    "name": "违规扣罚筛选", "id": "1700027635867", "preRelation": "and", "uniqueId": 260319100156014,
                    "op": "is null", "val": [null], "valOption": {},
                    "option": {"isReportFilter": false, "isWhereInAggr": true, "filterPattern": "Condition"}
                  },
                  {
                    "name": "广告类型", "id": "1700027635592", "preRelation": "and", "uniqueId": 260319100156015,
                    "op": "in", "val": ["2"],
                    "valOption": {"excludedVal": [], "previewVal": [], "trueAllSelected": false},
                    "option": {"isReportFilter": false, "isWhereInAggr": false, "customList": [], "displayType": "singleDropDownList", "filterPattern": "Accurate"}
                  },
                  {
                    "name": "消耗来源", "id": "1700027635596", "preRelation": "and", "uniqueId": 260319100156016,
                    "op": "not in", "val": ["31"],
                    "valOption": {"excludedVal": [], "previewVal": [], "trueAllSelected": false},
                    "option": {"isReportFilter": false, "isWhereInAggr": false, "customList": [], "displayType": "singleDropDownList", "filterPattern": "Accurate"}
                  },
                  {
                    "name": "账户类型 (综合)", "id": "1700027635877", "preRelation": "and", "uniqueId": 260319100156017,
                    "op": "in", "val": ["AD", "千川", "效果联盟", "智投通", "本地推"],
                    "valOption": {"labelValueMap": {}},
                    "option": {"isReportFilter": false, "isWhereInAggr": true, "desensitizationList": [], "customList": [], "displayType": "multiDropDownList", "filterPattern": "Accurate"}
                  }
                ],
                "periodCompare": [], "calculation": {"trendTable": {}}, "limit": 100000,
                "sort": {"type": "sort", "orderByList": [{"dependUniqueId": 3226075798895378, "depend": "time_8_1_1700027635351", "id": "time_8_1_1700027635351", "uniqueId": 3226075798895378, "order": "asc"}]}
              },
              "schema": {
                "colors": [], "rows": [], "reportFilterConfig": {"structType": "UpDown", "layoutSize": "Normal"},
                "dimensions": [
                  {"roleType": 0, "index": 0, "format": {"numFormat": {"precisionType": "decimalDigits", "suffix": "", "auto": false, "kSep": false, "precision": 2, "prefix": "", "unit": {"symbol": "", "ratio": 1}}, "displayName": "日期", "dataTypeName": "float"}, "aggrConf": {"timeGranularityNum": 1, "timeGranularityType": 8}, "id": "time_8_1_1700027635351", "dimMetId": 1700027635351, "location": "dimensions", "uniqueId": 3226075798895378, "isGeoField": false, "aeolusExpr": "p_date", "type": "string", "originId": "1700027635351", "euclidData": {"columnName": "p_date", "euclidPillId": "0", "olapType": 1, "isAdvance": false}},
                  {"roleType": 0, "index": 1, "format": {"displayName": "代理商名称", "contentType": "link"}, "aggrConf": {}, "id": "1700027635379", "dimMetId": 1700027635379, "location": "dimensions", "uniqueId": 2106984504856933, "isGeoField": false, "aeolusExpr": "`first_agent_customer_name`", "type": "string", "originId": "1700027635379", "euclidData": {"columnName": "first_agent_customer_name", "euclidPillId": "1097646", "olapType": 2, "isAdvance": false}},
                  {"roleType": 0, "index": 2, "format": {"displayName": "代理商 ID", "contentType": "link"}, "aggrConf": {}, "id": "1700027635376", "dimMetId": 1700027635376, "location": "dimensions", "uniqueId": 1883256841976180, "isGeoField": false, "aeolusExpr": "`first_agent_customer_id`", "type": "string", "originId": "1700027635376", "euclidData": {"columnName": "first_agent_customer_id", "euclidPillId": "1097645", "olapType": 2, "isAdvance": false}},
                  {"roleType": 0, "index": 3, "format": {"displayName": "代理商账户 ID", "contentType": "link"}, "aggrConf": {}, "id": "1700027635374", "dimMetId": 1700027635374, "location": "dimensions", "uniqueId": 3849698786128349, "isGeoField": false, "aeolusExpr": "`first_ad_agent_id`", "type": "string", "originId": "1700027635374", "euclidData": {"columnName": "first_ad_agent_id", "euclidPillId": "1472896", "olapType": 2, "isAdvance": false}},
                  {"roleType": 0, "index": 4, "format": {"displayName": "客户名称", "contentType": "link"}, "aggrConf": {}, "id": "1700027635395", "dimMetId": 1700027635395, "location": "dimensions", "uniqueId": 95334429272462, "isGeoField": false, "aeolusExpr": "`customer_name`", "type": "string", "originId": "1700027635395", "euclidData": {"columnName": "customer_name", "euclidPillId": "1097654", "olapType": 2, "isAdvance": false}},
                  {"roleType": 0, "index": 5, "format": {"displayName": "广告主 id", "contentType": "link"}, "aggrConf": {}, "id": "1700027635361", "dimMetId": 1700027635361, "location": "dimensions", "uniqueId": 9709234947584600, "isGeoField": false, "aeolusExpr": "`advertiser_id`", "type": "string", "originId": "1700027635361", "euclidData": {"columnName": "advertiser_id", "euclidPillId": "1097635", "olapType": 2, "isAdvance": false}},
                  {"roleType": 0, "index": 6, "format": {"displayName": "账户类型", "contentType": "link"}, "aggrConf": {}, "id": "1700027635877", "dimMetId": 1700027635877, "location": "dimensions", "uniqueId": 8330770953221995, "isGeoField": false, "aeolusExpr": "case\\nwhen `app_key` = - 1 then 'AD'\\nwhen `account_type` = 1 then '星图'\\nwhen `account_type` = 80 then '千川'\\nwhen `account_type` = 81 then '智投通'\\nwhen `account_type` = 10144 then '效果联盟'\\nwhen `account_type` = 10168 then '本地推'\\nelse toString(`account_type`)\\nend", "type": "string", "originId": "1700027635877", "euclidData": {"columnName": "cal_accType_appKey_1538981", "euclidPillId": "758882", "olapType": 2, "isAdvance": false}},
                  {"roleType": 0, "index": 7, "format": {"showFieldDescr": false, "displayName": "系统计算标签"}, "aggrConf": {}, "dimMetId": 1700050313795, "location": "dimensions", "uniqueId": 240118180154034, "isGeoField": false, "type": "string", "id": "1700050313795", "originId": "1700050313795"},
                  {"roleType": 0, "index": 8, "format": {"showFieldDescr": false, "displayName": "预结算标签"}, "aggrConf": {}, "dimMetId": 1700052500442, "location": "dimensions", "uniqueId": 240229141933021, "isGeoField": false, "type": "string", "id": "1700052500442", "originId": "1700052500442"},
                  {"roleType": 0, "index": 9, "format": {"showFieldDescr": false, "displayName": "报备标签"}, "aggrConf": {}, "dimMetId": 1700027635666, "location": "dimensions", "uniqueId": 240118180154043, "isGeoField": false, "type": "string", "id": "1700027635666", "originId": "1700027635666"},
                  {"roleType": 0, "index": 10, "format": {"showFieldDescr": false, "displayName": "综合报备标签"}, "aggrConf": {}, "isMetric": false, "dimMetId": 10000016871948, "location": "dimensions", "uniqueId": 260202175947065, "isGeoField": false, "type": "string", "id": "10000016871948", "originId": "10000016871948"},
                  {"roleType": 0, "index": 11, "format": {"displayName": "特殊报备记录", "contentType": "link"}, "aggrConf": {}, "id": "1700027635858", "dimMetId": 1700027635858, "location": "dimensions", "uniqueId": 8317676246222141, "isGeoField": false, "aeolusExpr": "case\\nwhen `newest_report_mode` = 1 and `report_operator_type` = 1 then '客户粒度走量报备'\\nwhen `newest_report_mode` = 2 and `report_operator_type`\\n= 1 then '账户粒度走量报备'\\nwhen `newest_report_mode` = 1 and `report_operator_type` = 2 then '客户粒度走量转自运营报备'\\nwhen `newest_report_mode` = 2 and `report_operator_type` = 2 then '账户粒度走量转自运营报备'\\nwhen `newest_report_mode` = 1 and `report_operator_type` = 3 then '客户粒度走量转收量报备'\\nwhen `newest_report_mode` = 2 and `report_operator_type` = 3 then '账户粒度走量转收量报备'\\nwhen `newest_report_mode` = 1 and `report_operator_type` = 4 then '客户粒度自运营转走量报备'\\nwhen `newest_report_mode` = 2 and `report_operator_type` = 4 then '账户粒度自运营转走量报备'\\nwhen `newest_report_mode` = 1 and `report_operator_type` = 5 then '客户粒度自运营转收量报备'\\nwhen `newest_report_mode` = 2 and `report_operator_type` = 5 then '账户粒度自运营转收量报备'\\nwhen `newest_report_mode` = 1 and `report_operator_type` = 6 then '客户粒度收量转自运营报备'\\nwhen `newest_report_mode` = 2 and `report_operator_type` = 6 then '账户粒度收量转自运营报备'\\nwhen `newest_report_mode` = 1 and `report_operator_type` = 7 then '客户粒度收量转走量报备'\\nwhen `newest_report_mode` = 2 and `report_operator_type` = 7 then '账户粒度收量转走量报备'\\nwhen `newest_report_mode` = 1 and `report_operator_type` = 8 then '客户粒度自运营确认报备'\\nwhen `newest_report_mode` = 2 and `report_operator_type` = 8 then '账户粒度自运营确认报备'\\nelse null\\nend", "type": "string", "originId": "1700027635858", "euclidData": {"columnName": "special_report_1538981", "euclidPillId": "735921", "olapType": 2, "isAdvance": false}},
                  {"roleType": 0, "index": 12, "format": {"displayName": "一级行业", "showFieldDescr": false, "contentType": "link"}, "aggrConf": {}, "dimMetId": 1700027635626, "location": "dimensions", "uniqueId": 240112143652064, "isGeoField": false, "type": "string", "id": "1700027635626", "originId": "1700027635626"},
                  {"roleType": 0, "index": 13, "format": {"displayName": "二级行业", "showFieldDescr": false, "contentType": "link"}, "aggrConf": {}, "dimMetId": 1700027635630, "location": "dimensions", "uniqueId": 240112143652055, "isGeoField": false, "type": "string", "id": "1700027635630", "originId": "1700027635630"},
                  {"roleType": 0, "index": 14, "format": {"displayName": "代理商优化师姓名", "contentType": "link"}, "aggrConf": {}, "id": "1700027635511", "dimMetId": 1700027635511, "location": "dimensions", "uniqueId": 5781261573748711, "isGeoField": false, "aeolusExpr": "`optimizer_name`", "type": "string", "originId": "1700027635511", "euclidData": {"columnName": "optimizer_name", "euclidPillId": "1097696", "olapType": 2, "isAdvance": false}},
                  {"roleType": 0, "index": 15, "format": {"displayName": "代理商优化师 id", "contentType": "link"}, "aggrConf": {}, "id": "1700027635509", "dimMetId": 1700027635509, "location": "dimensions", "uniqueId": 5449588919232160, "isGeoField": false, "aeolusExpr": "`optimizer_id`", "type": "string", "originId": "1700027635509", "euclidData": {"columnName": "optimizer_id", "euclidPillId": "1097695", "olapType": 2, "isAdvance": false}}
                ],
                "parameters": [], "whiteList": [], "cache": {"enable": true, "expire": null}, "details": [],
                "tableCalculation": {"rules": []},
                "extensions": {"list": [], "data": {}, "protocolVersion": 1}, "columns": [],
                "sort": {
                  "orderByList": [{"dependUniqueId": 3226075798895378, "depend": "time_8_1_1700027635351", "id": "time_8_1_1700027635351", "uniqueId": 3226075798895378, "order": "asc"}],
                  "type": "sort", "orderByListState": [{"dependUniqueId": 3226075798895378, "depend": "time_8_1_1700027635351", "id": "time_8_1_1700027635351", "uniqueId": 3226075798895378, "order": "asc"}]
                },
                "whereList": [
                  {
                    "uniqueId": 260319100156013, "id": "1700027635351", "location": "whereList", "dimMetId": 1700027635351, "originId": "1700027635351", "roleType": 0, "aggrConf": {}, "format": {}, "isMetric": false,
                    "preRelation": "and", "filter": {"op": "between", "val": ["[START_DATE]", "[END_DATE]"], "valOption": {"datetimeUnit": "day", "anchorOffset": 0, "hourSharp": true, "startDate": "[START_DATE]", "endDate": "[END_DATE]"}, "option": {"isReportFilter": false, "isWhereInAggr": false, "dateMode": "absolute"}},
                    "name": "日期分区", "dataSetId": 1648374, "subFilterIds": [], "index": 0, "showEditComponent": false
                  },
                  {
                    "uniqueId": 260319100156014, "id": "1700027635867", "location": "whereList", "dimMetId": 1700027635867, "originId": "1700027635867", "roleType": 0, "aggrConf": {}, "format": {"contentType": "link"}, "isMetric": false,
                    "preRelation": "and", "filter": {"op": "is null", "val": [null], "valOption": {}, "option": {"isReportFilter": false, "isWhereInAggr": true, "filterPattern": "Condition"}},
                    "name": "违规扣罚筛选", "dataSetId": 1648374, "subFilterIds": [], "index": 1, "showEditComponent": false
                  },
                  {
                    "uniqueId": 260319100156015, "id": "1700027635592", "location": "whereList", "dimMetId": 1700027635592, "originId": "1700027635592", "roleType": 0, "aggrConf": {}, "format": {}, "isMetric": false,
                    "preRelation": "and", "filter": {"op": "in", "val": ["2"], "valOption": {"excludedVal": [], "previewVal": [], "trueAllSelected": false}, "option": {"isReportFilter": false, "isWhereInAggr": false, "customList": [], "displayType": "singleDropDownList", "filterPattern": "Accurate"}},
                    "name": "广告类型", "dataSetId": 1648374, "subFilterIds": [], "index": 2, "showEditComponent": false
                  },
                  {
                    "uniqueId": 260319100156016, "id": "1700027635596", "location": "whereList", "dimMetId": 1700027635596, "originId": "1700027635596", "roleType": 0, "aggrConf": {}, "format": {}, "isMetric": false,
                    "preRelation": "and", "filter": {"op": "not in", "val": ["31"], "valOption": {"excludedVal": [], "previewVal": [], "trueAllSelected": false}, "option": {"isReportFilter": false, "isWhereInAggr": false, "customList": [], "displayType": "singleDropDownList", "filterPattern": "Accurate"}},
                    "name": "消耗来源", "dataSetId": 1648374, "subFilterIds": [], "index": 3, "showEditComponent": false
                  },
                  {
                    "uniqueId": 260319100156017, "id": "1700027635877", "location": "whereList", "dimMetId": 1700027635877, "originId": "1700027635877", "roleType": 0, "aggrConf": {}, "format": {"contentType": "link"}, "isMetric": false,
                    "preRelation": "and", "filter": {"op": "in", "val": ["AD", "千川", "效果联盟", "智投通", "本地推"], "valOption": {"labelValueMap": {}}, "option": {"isReportFilter": false, "isWhereInAggr": true, "desensitizationList": [], "customList": [], "displayType": "multiDropDownList", "filterPattern": "Accurate"}},
                    "name": "账户类型 (综合)", "dataSetId": 1648374, "subFilterIds": [], "index": 4, "showEditComponent": false
                  }
                ],
                "measures": [
                  {
                    "roleType": 1, "index": 0, "format": {"numFormat": {"precisionType": "decimalDigits", "suffix": "", "auto": false, "kSep": true, "precision": 2, "prefix": "", "type": "digit", "unit": {"symbol": "", "ratio": 1}}, "displayName": "总消耗", "contentType": "link", "dataTypeName": "float"},
                    "aggrConf": {"exprAggr": "sum("}, "id": "sum_1700027635586", "dimMetId": 1700027635586, "location": "measures", "uniqueId": 3352058279897183, "isGeoField": false, "aeolusExpr": "`performance_cost`", "type": "string", "originId": "1700027635586", "euclidData": {"columnName": "performance_cost", "euclidPillId": "1117835", "aggrType": 1, "olapType": 3, "isAdvance": false}
                  }
                ],
                "periodCompare": [], "subMeasures": [], "annotation": {"hash": "d751713988987e9331980363e24189ce"},
                "sizes": [], "enableNullJoin": false, "drill": [], "referenceLine": [],
                "realMetricTableRouteConfig": {"isRealMetricQuery": false},
                "display": {
                  "type": "table", "enableAdvisor": true,
                  "conf": {
                    "bodyFontUnderline": false, "fixedIndex": -1, "headerFontColor": "#333333", "headerColor": "#F7F8FA", "bodyFontSize": 12, "gridLine": true, "headerFontUnderline": false, "gridLineFrameWidth": 1, "headerFontSize": 12,
                    "alternateRowColor": "#FBFBFC", "headerBackground": true, "gridLineVertical": true, "colSpaceMode": "loose", "render": "dom", "gridLineFrameStyle": "solid",
                    "headerVertical": true, "alignDimensionRow": "auto", "autoWrap": true, "alignDimensionColumn": "auto", "gridLineVerticalWidth": 1, "version": 33,
                    "rowHeaderWidth": null, "gridLineVerticalStyle": "solid", "customFields": {"enable": true}, "gridLineHorizontal": true, "headerFontItalic": false,
                    "headerHorizontal": true, "gridLineFrame": true, "bodyFontItalic": false, "rowSpaceMode": "loose", "tableStyle": "classic", "alignMeasure": "right",
                    "gridLineColor": "#E1E4E8", "bodyFontColor": "#666666", "headerFontBold": true, "gridLineHorizontalStyle": "solid", "compactDirection": "horizontal", "alternateRow": true,
                    "gridLineHorizontalWidth": 1, "customColWidth": null, "specialValue": {"measures": "zero", "renderInvalid": "zero", "dimensions": "dash"},
                    "alignDimension": "left", "bodyFontBold": false, "display": "custom"
                  },
                  "queryType": "table",
                  "fieldsFormat": {
                    "time_8_1_1700027635351": {"numFormat": {"precisionType": "decimalDigits", "suffix": "", "auto": false, "kSep": false, "precision": 2, "prefix": "", "unit": {"symbol": "", "ratio": 1}}, "displayName": "日期", "dataTypeName": "float"},
                    "1700027635379": {"displayName": "代理商名称", "contentType": "link"},
                    "1700027635376": {"displayName": "代理商 ID", "contentType": "link"},
                    "1700027635374": {"displayName": "代理商账户 ID", "contentType": "link"},
                    "1700027635395": {"displayName": "客户名称", "contentType": "link"},
                    "1700027635361": {"displayName": "广告主 id", "contentType": "link"},
                    "1700027635877": {"displayName": "账户类型", "contentType": "link"},
                    "1700050313795": {"showFieldDescr": false, "displayName": "系统计算标签"},
                    "1700052500442": {"showFieldDescr": false, "displayName": "预结算标签"},
                    "1700027635666": {"showFieldDescr": false, "displayName": "报备标签"},
                    "10000016871948": {"showFieldDescr": false, "displayName": "综合报备标签"},
                    "1700027635858": {"displayName": "特殊报备记录", "contentType": "link"},
                    "1700027635626": {"displayName": "一级行业", "showFieldDescr": false, "contentType": "link"},
                    "1700027635630": {"displayName": "二级行业", "showFieldDescr": false, "contentType": "link"},
                    "1700027635511": {"displayName": "代理商优化师姓名", "contentType": "link"},
                    "1700027635509": {"displayName": "代理商优化师 id", "contentType": "link"},
                    "sum_1700027635586": {"numFormat": {"precisionType": "decimalDigits", "suffix": "", "auto": false, "kSep": true, "precision": 2, "prefix": "", "type": "digit", "unit": {"symbol": "", "ratio": 1}}, "displayName": "总消耗", "contentType": "link", "dataTypeName": "float"}
                  }
                }
              },
              "dashboardId": 16704
            }
            """;

        // 替换占位符
        return jsonTemplate
                .replace("[START_DATE]", startDate)
                .replace("[END_DATE]", endDate)
                .replace("[TIMESTAMP]", timestamp);
    }

    // 内部类，用于在 Lambda 表达式中传递 Token 状态
    private static class SniffedToken {
        String authToken = null;
        String externalHeader = "";
        String ttwid = "";
    }
}