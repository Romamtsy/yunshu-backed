package com.cool.modules.tiktok.service.impl;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.poi.excel.ExcelReader;
import cn.hutool.poi.excel.ExcelUtil;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.publics.oceanEngine.OceanEngineClient;
import com.cool.modules.general.entity.TokenEntity;
import com.cool.modules.general.service.TokenService;
import com.cool.modules.tiktok.entity.ChuanChuanHighQualityMaterialEntity;
import com.cool.modules.tiktok.mapper.ChuanChuanHighQualityMaterialMapper;
import com.cool.modules.tiktok.service.ChuanChuanFirstPublishMaterialService;
import com.cool.modules.tiktok.service.ChuanChuanHighQualityMaterialService;
import com.cool.modules.tiktok.service.util.ChuanChuanExcelRowReader;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Download;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.Cookie;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.WaitUntilState;
import com.mybatisflex.core.query.QueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ChuanChuanHighQualityMaterialServiceImpl
        extends BaseServiceImpl<ChuanChuanHighQualityMaterialMapper, ChuanChuanHighQualityMaterialEntity>
        implements ChuanChuanHighQualityMaterialService {

    @Resource
    private TokenService tokenService;

    @Resource
    private ChuanChuanFirstPublishMaterialService firstPublishMaterialService;

    private static final String LOGIN_EMAIL = "xiang.feng@sddtech.cn";
    private static final String LOGIN_PASSWORD = "Sdd-123456";
    private static final String USER_NAME_FIXED = "xiang.feng";
    private static final String LOGIN_URL = "https://agent.oceanengine.com/login";
    private static final String TARGET_URL = "https://agent.oceanengine.com/admin/rebateCalcInsight/incentive-insight-management/detail?policy_id=135&agent_access_info=%E6%9D%AD%E5%B7%9E%E4%B8%89%E8%BE%BE%E5%BE%B7%E7%A7%91%E6%8A%80%E6%9C%89%E9%99%90%E5%85%AC%E5%8F%B8&active_tab=2&active_incentive_id=138";
    private static final String DOWNLOAD_CENTER_URL = "https://agent.oceanengine.com/admin/download";
    private static final String TASK_KEYWORD = "\u4f18\u8d28\u7d20\u6750";
    private static final String API_URL = "https://agent.oceanengine.com/apps/rebate/backend/rebate-agent/incentive-insight/download/metric_show";
    private static final String DATA_SET_ID = "\u3010\u7b49\u5f85\u6293\u5305\u586b\u5165\u4f18\u8d28\u7d20\u6750\u6570\u636e\u96c6ID\u3011";
    private static final String REPORT_ID = "\u3010\u7b49\u5f85\u6293\u5305\u586b\u5165\u4f18\u8d28\u7d20\u6750\u62a5\u8868ID\u3011";

    private static final String ACCOUNT_TYPE = "QIANCHUAN";
    private static final String HIGH_QUALITY_LABEL = "ECP_HIGH_QUALITY_MATERIAL";
    private static final int DEFAULT_PAGE_SIZE = 100;
    private static final String OFFICIAL_API_BASE = "https://api.oceanengine.com/open_api/";
    private static final String API_REBATE_CREATE_TASK = OFFICIAL_API_BASE + "2/file/rebate/common_download/create_task/";
    private static final String API_REBATE_TASK_LIST = OFFICIAL_API_BASE + "2/file/rebate/common_download/get_download_task_list/";
    private static final String API_REBATE_DOWNLOAD_FILE = OFFICIAL_API_BASE + "2/file/rebate/common_download/download_file/";
    private static final long DEFAULT_AGENT_ID = 1696270386395213L;
    private static final int TASK_STATUS_INIT = 1;
    private static final int TASK_STATUS_PROCESSING = 2;
    private static final int TASK_STATUS_SUCCEED = 3;
    private static final int TASK_STATUS_FAILED = 4;

    @Override
    public void syncData() {
        syncData(null);
    }

    @Override
    public void syncData(String periodParam) {
        if (periodParam != null && !periodParam.isBlank()) {
            log("RPA download center sync ignores period param, period=" + periodParam);
        }
        syncDataByDownloadCenter();
    }

    public void syncDailyHighQualityThenFirstPublish() {
        log("daily sequential sync start: high quality -> first publish");
        syncData();
        log("daily sequential sync high quality finished, start first publish");
        firstPublishMaterialService.syncData();
        log("daily sequential sync finished");
    }

    private void syncDataByOfficialApi(String periodParam) {
        String accessToken = resolveAccessToken();
        long agentId = resolveAgentId();
        String period = periodParam != null && !periodParam.isBlank() ? periodParam : resolvePeriod();
        log("official api sync start, agentId=" + agentId + ", period=" + period);

        String queryId = createOfficialDownloadTask(accessToken, agentId, period);
        log("official create task ok, queryId=" + queryId);

        String taskId = waitOfficialTaskId(accessToken, agentId, queryId);
        log("official task succeed, taskId=" + taskId);

        downloadOfficialFileAndSave(accessToken, agentId, taskId);
        log("official api sync finished");
    }

    private String createOfficialDownloadTask(String accessToken, long agentId, String period) {
        int year = LocalDate.now().getYear();
        int monthInt = LocalDate.now().getMonthValue();
        try {
            if (period != null && period.contains("-")) {
                String[] parts = period.split("-");
                year = Integer.parseInt(parts[0]);
                monthInt = Integer.parseInt(parts[1]);
            }
        } catch (Exception e) {
            log("parse period failed, fallback to current month, period=" + period + ", reason=" + e.getMessage());
        }
        int quarter = (monthInt + 2) / 3;

        JSONObject body = new JSONObject();
        body.put("agent_id", agentId);
        body.put("year", year);
        body.put("quarter", quarter);
        body.put("month", String.valueOf(monthInt));

        log("official create common task request body=" + body);
        try (HttpResponse response = HttpRequest.post(API_REBATE_CREATE_TASK)
                .header("Content-Type", "application/json")
                .header("Access-Token", accessToken)
                .header("Connection", "close")
                .body(body.toJSONString())
                .timeout(120000)
                .execute()) {
            JSONObject json = parseJsonResponse(response, "create download task");
            JSONObject data = json.getJSONObject("data");
            String queryId = data != null ? data.getString("query_id") : null;
            if (queryId == null || queryId.isBlank()) {
                throw new RuntimeException("Official create task response has no query_id: " + json);
            }
            return queryId;
        }
    }

    private String waitOfficialTaskId(String accessToken, long agentId, String queryId) {
        long deadline = System.currentTimeMillis() + 120000;
        int attempt = 1;
        while (System.currentTimeMillis() < deadline) {
            JSONObject json = null;
            try {
                json = queryOfficialTaskList(accessToken, agentId, queryId);
            } catch (Exception e) {
                log("official poll attempt " + attempt + " failed, error: " + e.getMessage() + ", will retry");
            }
            if (json != null) {
                JSONObject data = json.getJSONObject("data");
                JSONArray queryList = data == null ? null : data.getJSONArray("query_list");
                JSONObject firstQuery = (queryList == null || queryList.isEmpty()) ? null : queryList.getJSONObject(0);

                int queryStatus = firstQuery == null ? 0 : firstQuery.getIntValue("query_status");
                log("official poll attempt " + attempt + ", queryStatus=" + queryStatus + ", response=" + json);
                if (queryStatus == TASK_STATUS_SUCCEED) {
                    JSONArray taskList = null;
                    if (data != null) {
                        taskList = data.getJSONArray("task_list");
                    }
                    if ((taskList == null || taskList.isEmpty()) && firstQuery != null) {
                        taskList = firstQuery.getJSONArray("task_list");
                    }
                    if (taskList == null || taskList.isEmpty()) {
                        throw new RuntimeException("Official task succeeded but task_list is empty: " + json);
                    }
                    String taskId = firstString(taskList.getJSONObject(0), null, "task_id", "taskId");
                    if (taskId == null || taskId.isBlank()) {
                        throw new RuntimeException("Official task list has no task_id: " + json);
                    }
                    return taskId;
                }
                if (queryStatus == TASK_STATUS_FAILED) {
                    throw new RuntimeException("Official material download task failed: " + json);
                }
                if (queryStatus != TASK_STATUS_INIT && queryStatus != TASK_STATUS_PROCESSING) {
                    log("official task status is unknown, keep polling: " + queryStatus);
                }
            }
            sleepQuietly(5000);
            attempt++;
        }
        throw new RuntimeException("Official material download task timed out, queryId=" + queryId);
    }

    private JSONObject queryOfficialTaskList(String accessToken, long agentId, String queryId) {
        try (HttpResponse response = HttpRequest.get(API_REBATE_TASK_LIST)
                .header("Access-Token", accessToken)
                .header("Connection", "close")
                .form("agent_id", agentId)
                .form("query_id", queryId)
                .timeout(120000)
                .execute()) {
            return parseJsonResponse(response, "query download task list");
        }
    }

    private void downloadOfficialFileAndSave(String accessToken, long agentId, String taskId) {
        try (HttpResponse response = HttpRequest.get(API_REBATE_DOWNLOAD_FILE)
                .header("Access-Token", accessToken)
                .header("Connection", "close")
                .form("agent_id", agentId)
                .form("task_id", taskId)
                .timeout(120000)
                .execute()) {
            saveOfficialDownloadResponse(response, accessToken);
        }
    }

    private void saveOfficialDownloadResponse(HttpResponse response, String accessToken) {
        if (!response.isOk()) {
            throw new RuntimeException("Official download file HTTP failed: " + response.getStatus() + ", body=" + response.body());
        }
        String contentType = response.header("Content-Type");
        if (contentType != null && contentType.contains("application/json")) {
            JSONObject json = JSONObject.parseObject(response.body());
            assertOceanEngineSuccess(json, "download file");
            String url = firstString(json, null,
                    "data.url", "data.download_url", "data.downloadUrl", "data.file_url", "data.fileUrl", "url", "download_url", "downloadUrl");
            if (url == null || url.isBlank()) {
                Object data = json.get("data");
                if (data instanceof String dataText && dataText.startsWith("http")) {
                    url = dataText;
                }
            }
            if (url == null || url.isBlank()) {
                throw new RuntimeException("Official download file response has no file url: " + json);
            }
            log("official download file url received");
            try (HttpResponse fileResponse = HttpRequest.get(url)
                    .header("Access-Token", accessToken)
                    .header("Connection", "close")
                    .timeout(120000)
                    .execute()) {
                saveOfficialDownloadResponse(fileResponse, accessToken);
            }
            return;
        }

        log("Non-JSON download response received, status=" + response.getStatus() + ", contentType=" + contentType);
        boolean isCsv = (contentType != null && (contentType.contains("text/plain") || contentType.contains("csv")));
        byte[] bodyBytes = response.bodyBytes();
        int byteCount = bodyBytes == null ? 0 : bodyBytes.length;
        log("Response body size in bytes: " + byteCount);

        if (isCsv && bodyBytes != null && byteCount > 0) {
            try {
                String csvText = new String(bodyBytes, java.nio.charset.StandardCharsets.UTF_8);
                log("FULL CSV CONTENT RECEIVED:\n" + csvText);
                List<ChuanChuanHighQualityMaterialEntity> rows = readRowsFromCsv(csvText);
                log("official CSV parsed rows=" + rows.size());
                overwriteAll(rows);
                log("official database overwrite finished, rows=" + rows.size());
            } catch (Exception e) {
                throw new RuntimeException("Parse official CSV failed: " + e.getMessage(), e);
            }
        } else {
            try (InputStream inputStream = response.bodyStream()) {
                List<ChuanChuanHighQualityMaterialEntity> rows = readRows(inputStream);
                log("official Excel parsed rows=" + rows.size());
                overwriteAll(rows);
                log("official database overwrite finished, rows=" + rows.size());
            } catch (Exception e) {
                throw new RuntimeException("Parse official Excel stream failed: " + e.getMessage(), e);
            }
        }
    }

    private List<ChuanChuanHighQualityMaterialEntity> readRowsFromCsv(String csvText) {
        List<ChuanChuanHighQualityMaterialEntity> list = new ArrayList<>();
        cn.hutool.core.text.csv.CsvReadConfig config = new cn.hutool.core.text.csv.CsvReadConfig();
        config.setContainsHeader(true);
        cn.hutool.core.text.csv.CsvReader csvReader = cn.hutool.core.text.csv.CsvUtil.getReader(config);
        cn.hutool.core.text.csv.CsvData csvData = csvReader.read(new java.io.StringReader(csvText));
        List<cn.hutool.core.text.csv.CsvRow> rows = csvData.getRows();
        for (cn.hutool.core.text.csv.CsvRow row : rows) {
            ChuanChuanHighQualityMaterialEntity entity = new ChuanChuanHighQualityMaterialEntity();
            entity.setAdvertiserId(toText(row.getByName("advertiser_id")));
            entity.setCustomerName(toText(row.getByName("customer_name")));
            entity.setAgentName(toText(row.getByName("agent_name")));
            entity.setAgentId(toText(row.getByName("agent_id")));
            entity.setAgentGroupName(toText(row.getByName("agent_group_name")));
            entity.setMaterialId(toText(row.getByName("material_id")));
            
            entity.setAgentCompanyName(toText(row.getByName("agent_company_name")));
            entity.setAgentCompanyId(toText(row.getByName("agent_company_id")));
            entity.setCustomerGroupName(toText(row.getByName("customer_group_name")));
            entity.setCustomerGroupId(toText(row.getByName("customer_group_id")));
            
            String materialTags = row.getByName("material_tags");
            String isCalHigh = row.getByName("is_cal_high_material_cost_rebate");
            if ((materialTags != null && materialTags.contains("HIGH_QUALITY_MATERIAL")) 
                    || "1".equals(isCalHigh) || "true".equalsIgnoreCase(isCalHigh)) {
                entity.setIsHighQuality("是");
            } else {
                entity.setIsHighQuality("否");
            }
            
            entity.setHighQualityPerformance(toDouble(row.getByName("high_material_cost_rebate_rate")));
            
            if (materialTags != null && materialTags.contains("STAR")) {
                entity.setIsStarHighQuality("是");
            } else {
                entity.setIsStarHighQuality("否");
            }
            
            if (entity.getAdvertiserId() != null || entity.getMaterialId() != null) {
                list.add(entity);
            }
        }
        return list;
    }

    private JSONObject parseJsonResponse(HttpResponse response, String action) {
        if (!response.isOk()) {
            throw new RuntimeException("Official " + action + " HTTP failed: " + response.getStatus() + ", body=" + response.body());
        }
        JSONObject json = JSONObject.parseObject(response.body());
        assertOceanEngineSuccess(json, action);
        return json;
    }

    private void assertOceanEngineSuccess(JSONObject json, String action) {
        Integer code = json.getInteger("code");
        if (code != null && code != 0) {
            throw new RuntimeException("Official " + action + " failed, code=" + code
                    + ", message=" + firstString(json, null, "message", "msg") + ", body=" + json);
        }
    }

    private String resolveAccessToken() {
        String configured = firstNonBlank(
                System.getProperty("chuanchuan.rebate.access-token"),
                System.getenv("CHUANCHUAN_REBATE_ACCESS_TOKEN")
        );
        if (configured != null) {
            return configured;
        }
        String dbToken = loadDbToken("qianchuan");
        if (dbToken != null) {
            return dbToken;
        }
        dbToken = loadDbToken("ad");
        if (dbToken != null) {
            return dbToken;
        }
        throw new RuntimeException("Missing Access-Token. Set -Dchuanchuan.rebate.access-token=xxx or CHUANCHUAN_REBATE_ACCESS_TOKEN, or store qianchuan/ad token in token table.");
    }

    private String loadDbToken(String tokenType) {
        try {
            List<TokenEntity> tokens = tokenService.list(QueryWrapper.create().eq(TokenEntity::getTokenType, tokenType));
            if (tokens != null && !tokens.isEmpty()) {
                return firstNonBlank(tokens.get(0).getAccessToken());
            }
        } catch (Exception e) {
            log("load token from db failed for tokenType=" + tokenType + ", reason=" + e.getMessage());
        }
        return null;
    }

    private long resolveAgentId() {
        String configured = firstNonBlank(
                System.getProperty("chuanchuan.rebate.agent-id"),
                System.getenv("CHUANCHUAN_REBATE_AGENT_ID")
        );
        if (configured == null) {
            return DEFAULT_AGENT_ID;
        }
        return Long.parseLong(configured);
    }

    private String resolvePeriod() {
        String configured = firstNonBlank(
                System.getProperty("chuanchuan.rebate.period"),
                System.getenv("CHUANCHUAN_REBATE_PERIOD")
        );
        return configured == null ? YearMonth.now().toString() : configured;
    }

    private String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted while waiting official task", e);
        }
    }

    private void syncDataByDownloadCenter() {
        try (Playwright playwright = Playwright.create()) {
            boolean headless = Boolean.parseBoolean(System.getProperty("chuanchuan.browser.headless", "false"));
            log("start sync, headless=" + headless);
            Browser browser = playwright.chromium().launch(new BrowserType.LaunchOptions()
                    .setHeadless(headless)
                    .setArgs(Arrays.asList("--disable-blink-features=AutomationControlled", "--disable-infobars", "--no-sandbox")));
            BrowserContext context = browser.newContext(new Browser.NewContextOptions()
                    .setViewportSize(1920, 1080)
                    .setAcceptDownloads(true));
            context.addInitScript("Object.defineProperty(navigator, 'webdriver', {get: () => undefined})");
            Page page = context.newPage();

            log("step 1/7 login, url=" + LOGIN_URL);
            login(page);
            log("login ok, current url=" + page.url());
            log("step 2/7 navigate material dashboard");
            page.navigate(TARGET_URL, new Page.NavigateOptions()
                    .setWaitUntil(WaitUntilState.DOMCONTENTLOADED)
                    .setTimeout(120000));
            waitForMaterialDashboardReady(page);
            log("dashboard loaded, current url=" + page.url());

            log("step 3/7 click export/download entry");
            clickExportButton(page);
            long exportSubmittedAt = System.currentTimeMillis();
            log("export task submitted at " + exportSubmittedAt);
            page.waitForTimeout(3000);

            log("step 4/7 navigate download center");
            page.navigate(DOWNLOAD_CENTER_URL, new Page.NavigateOptions()
                    .setWaitUntil(WaitUntilState.DOMCONTENTLOADED)
                    .setTimeout(60000));
            log("download center loaded, current url=" + page.url());
            log("step 5/7 wait for matched task");
            Locator matchedRow = waitForDownloadTask(page, exportSubmittedAt);
            log("matched download task row, step 6/7 click row download");
            Download download = page.waitForDownload(() -> clickDownloadInRow(matchedRow));
            log("download captured, suggested filename=" + download.suggestedFilename());
            Path downloadedFile = saveDownloadedFile(download);
            try (InputStream inputStream = Files.newInputStream(downloadedFile)) {
                log("step 7/7 parse Excel stream by SAX and overwrite database");
                List<ChuanChuanHighQualityMaterialEntity> rows = readRows(inputStream);
                log("parsed rows=" + rows.size());
                overwriteAll(rows);
                log("database overwrite finished, rows=" + rows.size());
            }
        } catch (Exception e) {
            log("sync failed: " + e.getMessage());
            throw new RuntimeException("Download center sync high quality material failed: " + e.getMessage(), e);
        }
    }

    private void waitForMaterialDashboardReady(Page page) {
        long deadline = System.currentTimeMillis() + 120000;
        int attempt = 1;
        while (System.currentTimeMillis() < deadline) {
            String bodyText = safeBodyText(page);
            boolean ready = bodyText.contains("\u6307\u6807\u62ab\u9732")
                    || bodyText.contains(TASK_KEYWORD)
                    || page.locator(".rebate-custom-card-title:has-text('\u6307\u6807\u62ab\u9732'), .i-icon-download")
                    .count() > 0;
            log("dashboard readiness attempt " + attempt + ", ready=" + ready
                    + ", url=" + page.url()
                    + ", bodySnippet=" + bodyText.substring(0, Math.min(bodyText.length(), 120)).replaceAll("\\s+", " "));
            if (ready) {
                page.waitForTimeout(3000);
                return;
            }
            page.waitForTimeout(3000);
            attempt++;
        }
        throw new RuntimeException("Material dashboard did not show metric disclosure within 120s. Current url="
                + page.url() + ", body snippet=" + safeBodyText(page).substring(0, Math.min(safeBodyText(page).length(), 500)));
    }

    private Path saveDownloadedFile(Download download) throws Exception {
        Path downloadDir = Path.of("downloads");
        Files.createDirectories(downloadDir);
        Path filePath = downloadDir.resolve(download.suggestedFilename());
        download.saveAs(filePath);
        log("download saved to " + filePath.toAbsolutePath());
        return filePath;
    }

    private void login(Page page) {
        page.navigate(LOGIN_URL, new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED).setTimeout(60000));
        page.waitForTimeout(2000);
        try {
            page.locator("input[placeholder*='\u90ae\u7bb1']").fill(LOGIN_EMAIL);
            page.locator("input[type='password']").fill(LOGIN_PASSWORD);
            clickIfVisible(page, ".account-center-agreement-check", 3000);
            page.locator(".account-center-submit button").click();
        } catch (Exception e) {
            System.out.println("Login form fill skipped or failed: " + e.getMessage());
        }
        long startTime = System.currentTimeMillis();
        while (System.currentTimeMillis() - startTime < 60000) {
            page.waitForTimeout(2000);
            log("login waiting, current url=" + page.url());
            if (!page.url().contains("/login") && !LOGIN_URL.equals(page.url())) {
                return;
            }
        }
        throw new RuntimeException("Login did not leave login page. Current url: " + page.url());
    }

    private void clickExportButton(Page page) {
        log("scan export selectors on dashboard");
        if (clickMetricDisclosureDownloadButton(page)) {
            return;
        }
        String[] selectors = {
                "button:has-text('\u4e0b\u8f7d')",
                "a:has-text('\u4e0b\u8f7d')",
                "span:has-text('\u4e0b\u8f7d')",
                "div:has-text('\u4e0b\u8f7d')",
                "button:has-text('\u5bfc\u51fa')",
                "a:has-text('\u5bfc\u51fa')",
                "span:has-text('\u5bfc\u51fa')",
                "div:has-text('\u5bfc\u51fa')",
                "button:has-text('\u6307\u6807\u62ab\u9732')",
                "a:has-text('\u6307\u6807\u62ab\u9732')",
                "span:has-text('\u6307\u6807\u62ab\u9732')",
                "div:has-text('\u6307\u6807\u62ab\u9732')",
                "[aria-label*='\u4e0b\u8f7d']",
                "[title*='\u4e0b\u8f7d']",
                "[aria-label*='\u5bfc\u51fa']",
                "[title*='\u5bfc\u51fa']"
        };
        for (String selector : selectors) {
            try {
                Locator locator = page.locator(selector).first();
                if (locator.isVisible(new Locator.IsVisibleOptions().setTimeout(2500))) {
                    log("click export by selector: " + selector);
                    locator.scrollIntoViewIfNeeded();
                    locator.click(new Locator.ClickOptions().setTimeout(10000));
                    return;
                }
            } catch (PlaywrightException ignored) {
            }
        }
        String[] keywords = {
                "\u4e0b\u8f7d",
                "\u5bfc\u51fa",
                "\u6307\u6807\u62ab\u9732",
                "\u62a5\u8868\u4e0b\u8f7d",
                "\u6570\u636e\u4e0b\u8f7d",
                "\u4e0b\u8f7d\u660e\u7ec6",
                "\u5bfc\u51fa\u660e\u7ec6",
                "\u6570\u636e\u5bfc\u51fa"
        };
        if (clickByTextKeyword(page, keywords)) {
            return;
        }
        String bodyText = safeBodyText(page);
        log("clickable candidates: " + collectClickableCandidates(page));
        throw new RuntimeException("Cannot find material export/download button. Body snippet: "
                + bodyText.substring(0, Math.min(bodyText.length(), 500)));
    }

    private boolean clickMetricDisclosureDownloadButton(Page page) {
        Object clicked = page.evaluate("""
                () => {
                  const visible = (el) => {
                    const rect = el.getBoundingClientRect();
                    const style = window.getComputedStyle(el);
                    return rect.width > 0 && rect.height > 0
                      && style.visibility !== 'hidden'
                      && style.display !== 'none'
                      && style.opacity !== '0';
                  };
                  const title = Array.from(document.querySelectorAll('.rebate-custom-card-title, h2, [data-auto-id="oc-title"]'))
                    .find(el => (el.innerText || el.textContent || '').includes('指标披露') && visible(el));
                  if (!title) {
                    return '';
                  }
                  const card = title.closest('[data-auto-id="oc-card"], .oc-byted-card') || title.parentElement;
                  if (!card) {
                    return '';
                  }
                  const icons = Array.from(card.querySelectorAll('.i-icon-download, [class*="icon-download"], svg'));
                  for (const icon of icons) {
                    const button = icon.closest('button, [role="button"], .oc-byted-button');
                    if (button && visible(button)) {
                      button.scrollIntoView({block: 'center', inline: 'center'});
                      button.click();
                      return '指标披露 download icon';
                    }
                  }
                  const extraButtons = Array.from(card.querySelectorAll('.rebate-custom-table__header__extra button'));
                  for (const button of extraButtons) {
                    if (visible(button)) {
                      button.scrollIntoView({block: 'center', inline: 'center'});
                      button.click();
                      return '指标披露 header extra button';
                    }
                  }
                  return '';
                }
                """);
        if (clicked instanceof String clickedText && !clickedText.isBlank()) {
            log("click export by metric disclosure card: " + clickedText);
            return true;
        }
        return false;
    }

    private boolean clickByTextKeyword(Page page, String[] keywords) {
        Object clicked = page.evaluate("""
                (keywords) => {
                  const candidates = Array.from(document.querySelectorAll(
                    'button,a,span,div,[role="button"],[class*="button"],[class*="Button"]'
                  ));
                  const visible = (el) => {
                    const rect = el.getBoundingClientRect();
                    const style = window.getComputedStyle(el);
                    return rect.width > 0 && rect.height > 0
                      && style.visibility !== 'hidden'
                      && style.display !== 'none'
                      && style.opacity !== '0';
                  };
                  for (const keyword of keywords) {
                    for (const el of candidates) {
                      const text = [
                        el.innerText,
                        el.textContent,
                        el.getAttribute('title'),
                        el.getAttribute('aria-label')
                      ].filter(Boolean).join(' ');
                      if (!text.includes(keyword) || !visible(el)) {
                        continue;
                      }
                      const target = el.closest('button,a,[role="button"],[class*="button"],[class*="Button"]') || el;
                      target.scrollIntoView({block: 'center', inline: 'center'});
                      target.click();
                      return keyword + ' => ' + text.slice(0, 80);
                    }
                  }
                  return '';
                }
                """, Arrays.asList(keywords));
        if (clicked instanceof String clickedText && !clickedText.isBlank()) {
            log("click export by keyword: " + clickedText);
            return true;
        }
        return false;
    }

    private Locator waitForDownloadTask(Page page, long exportSubmittedAt) {
        long deadline = System.currentTimeMillis() + 120000;
        int attempt = 1;
        while (System.currentTimeMillis() < deadline) {
            log("poll download center attempt " + attempt + ", url=" + page.url());
            page.waitForLoadState(LoadState.DOMCONTENTLOADED, new Page.WaitForLoadStateOptions().setTimeout(30000));
            Locator row = findMatchedDownloadRow(page, exportSubmittedAt);
            if (row != null) {
                log("download task matched at attempt " + attempt);
                return row;
            }
            log("download task not ready, wait 1s");
            page.waitForTimeout(1000);
            attempt++;
        }
        throw new RuntimeException("Download center task timeout for keyword: " + TASK_KEYWORD
                + ". Latest page snippet: " + safeBodyText(page).substring(0, Math.min(safeBodyText(page).length(), 500)));
    }

    private Locator findMatchedDownloadRow(Page page, long exportSubmittedAt) {
        Locator rows = page.locator(".byted-Table-Body .byted-Table-Row, tbody tr, .semi-table-row, .download-center-list-item");
        int count = Math.min(rows.count(), 80);
        for (int i = 0; i < count; i++) {
            Locator row = rows.nth(i);
            String text;
            try {
                text = row.innerText(new Locator.InnerTextOptions().setTimeout(2000));
            } catch (PlaywrightException e) {
                continue;
            }
            if (!text.contains(TASK_KEYWORD)) {
                continue;
            }
            long taskTime = parseTaskTimeMillis(text);
            boolean timeMatched = taskTime < 0 || taskTime >= exportSubmittedAt - 120000;
            boolean ready = text.contains("\u4efb\u52a1\u5b8c\u6210") && findDownloadAction(row) != null;
            log("candidate row: timeMatched=" + timeMatched + ", ready=" + ready + ", text="
                    + text.replaceAll("\\s+", " ").substring(0, Math.min(text.replaceAll("\\s+", " ").length(), 180)));
            if (timeMatched && ready) {
                return row;
            }
        }
        return null;
    }

    private void clickDownloadInRow(Locator row) {
        Locator action = findDownloadAction(row);
        if (action == null) {
            throw new RuntimeException("Matched download center row has no visible download action.");
        }
        action.scrollIntoViewIfNeeded();
        action.click(new Locator.ClickOptions().setTimeout(10000));
    }

    private String collectClickableCandidates(Page page) {
        Object result = page.evaluate("""
                () => Array.from(document.querySelectorAll(
                  'button,a,[role="button"],span,div,[title],[aria-label]'
                ))
                .filter(el => {
                  const rect = el.getBoundingClientRect();
                  const style = window.getComputedStyle(el);
                  return rect.width > 0 && rect.height > 0
                    && style.visibility !== 'hidden'
                    && style.display !== 'none'
                    && style.opacity !== '0';
                })
                .map(el => [el.innerText, el.textContent, el.getAttribute('title'), el.getAttribute('aria-label')]
                  .filter(Boolean).join(' ').replace(/\\s+/g, ' ').trim())
                .filter(Boolean)
                .slice(0, 80)
                .join(' || ')
                """);
        return result == null ? "" : String.valueOf(result);
    }

    private void log(String message) {
        System.out.println("[ChuanChuanMaterialSync][" + TASK_KEYWORD + "] " + message);
    }

    private Locator findDownloadAction(Locator scope) {
        String[] selectors = {
                "a:has-text('\u4e0b\u8f7d')",
                "button:has-text('\u4e0b\u8f7d')",
                "span:has-text('\u4e0b\u8f7d')",
                ".byted-Table-Cell:has-text('\u4e0b\u8f7d') span:has-text('\u4e0b\u8f7d')"
        };
        for (String selector : selectors) {
            try {
                Locator action = scope.locator(selector).first();
                if (action.isVisible(new Locator.IsVisibleOptions().setTimeout(1000))) {
                    return action;
                }
            } catch (PlaywrightException ignored) {
            }
        }
        return null;
    }

    private boolean clickIfVisible(Page page, String selector, int timeout) {
        try {
            Locator locator = page.locator(selector).first();
            if (locator.isVisible(new Locator.IsVisibleOptions().setTimeout(timeout))) {
                locator.click();
                return true;
            }
        } catch (PlaywrightException ignored) {
        }
        return false;
    }

    private long parseTaskTimeMillis(String text) {
        Matcher matcher = Pattern.compile("(20\\d{2}[-/]\\d{1,2}[-/]\\d{1,2}\\s+\\d{1,2}:\\d{1,2}(?::\\d{1,2})?)").matcher(text);
        if (!matcher.find()) {
            return -1;
        }
        String value = matcher.group(1).replace('/', '-');
        DateTimeFormatter formatter = value.length() == 16
                ? DateTimeFormatter.ofPattern("yyyy-M-d H:mm")
                : DateTimeFormatter.ofPattern("yyyy-M-d H:mm:ss");
        return LocalDateTime.parse(value, formatter).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private String safeBodyText(Page page) {
        try {
            return page.locator("body").innerText(new Locator.InnerTextOptions().setTimeout(5000));
        } catch (Exception e) {
            return "";
        }
    }

    private void syncDataByHttpMetricShow() {
        SniffedCredential credential = runHeadlessSniffer();
        if (credential.cookieStr == null || credential.cookieStr.isBlank()) {
            throw new RuntimeException("No browser cookie captured. Last browser url: " + credential.lastUrl
                    + ". If it is still login page, run with -Dchuanchuan.browser.headless=false to inspect captcha or login selectors.");
        }
        String payload = credential.metricPayload == null || credential.metricPayload.isBlank()
                ? buildPayload()
                : credential.metricPayload;
        payload = normalizeMetricPayload(payload);
        String apiUrl = credential.metricUrl == null || credential.metricUrl.isBlank()
                ? API_URL
                : credential.metricUrl;
        downloadAndSave(credential, apiUrl, payload);
    }

    public int importLocalExcel(String filePath) {
        try (InputStream inputStream = Files.newInputStream(Path.of(filePath))) {
            List<ChuanChuanHighQualityMaterialEntity> list = readRows(inputStream);
            overwriteAll(list);
            return list.size();
        } catch (Exception e) {
            throw new RuntimeException("Import local high quality material Excel failed: " + e.getMessage(), e);
        }
    }

    public int syncHighQualityMaterials(String accessToken, List<String> advertiserIds) {
        if (accessToken == null || accessToken.isBlank() || advertiserIds == null || advertiserIds.isEmpty()) {
            return 0;
        }
        int savedCount = 0;
        for (String advertiserId : advertiserIds) {
            if (advertiserId != null && !advertiserId.isBlank()) {
                savedCount += syncOneAdvertiser(accessToken, advertiserId.trim());
            }
        }
        return savedCount;
    }

    public int syncHighQualityMaterials(String accessToken, String advertiserId) {
        return syncHighQualityMaterials(accessToken, Collections.singletonList(advertiserId));
    }

    private SniffedCredential runHeadlessSniffer() {
        SniffedCredential credential = new SniffedCredential();
        try (Playwright playwright = Playwright.create()) {
            boolean headless = Boolean.parseBoolean(System.getProperty("chuanchuan.browser.headless", "true"));
            Browser browser = playwright.chromium().launch(new BrowserType.LaunchOptions()
                    .setHeadless(headless)
                    .setArgs(Arrays.asList("--disable-blink-features=AutomationControlled", "--disable-infobars", "--no-sandbox")));
            BrowserContext context = browser.newContext(new Browser.NewContextOptions().setViewportSize(1920, 1080));
            context.addInitScript("Object.defineProperty(navigator, 'webdriver', {get: () => undefined})");
            Page page = context.newPage();
            page.onRequest(request -> {
                String requestUrl = request.url();
                if (requestUrl.contains("/download/metric_show")) {
                    credential.metricUrl = requestUrl;
                    credential.metricPayload = request.postData();
                    System.out.println("Captured metric_show request payload from page.");
                }
            });

            page.navigate(LOGIN_URL);
            page.waitForTimeout(2000);
            try {
                page.locator("input[placeholder*='\u90ae\u7bb1']").fill(LOGIN_EMAIL);
                page.locator("input[type='password']").fill(LOGIN_PASSWORD);
                page.locator(".account-center-agreement-check").click();
                page.locator(".account-center-submit button").click();
            } catch (Exception e) {
                System.out.println("Login form fill skipped or failed: " + e.getMessage());
            }

            long startTime = System.currentTimeMillis();
            while (System.currentTimeMillis() - startTime < 60000) {
                page.waitForTimeout(2000);
                credential.lastUrl = page.url();
                if (!page.url().contains("/login") && !LOGIN_URL.equals(page.url())) {
                    break;
                }
            }

            page.navigate(TARGET_URL);
            page.waitForLoadState(LoadState.NETWORKIDLE);
            page.waitForTimeout(3000);
            credential.lastUrl = page.url();
            List<Cookie> cookies = context.cookies();
            credential.cookieStr = cookies.stream()
                    .map(cookie -> cookie.name + "=" + cookie.value)
                    .collect(Collectors.joining("; "));
        }
        return credential;
    }

    private void downloadAndSave(SniffedCredential credential, String apiUrl, String payload) {
        try (HttpResponse response = HttpRequest.post(apiUrl)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/plain, */*")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                .header("Origin", "https://agent.oceanengine.com")
                .header("Referer", TARGET_URL)
                .header("Cookie", credential.cookieStr)
                .header("Connection", "close")
                .body(payload)
                .timeout(120000)
                .execute()) {
            saveFromResponse(response, credential.cookieStr);
        } catch (Exception e) {
            throw new RuntimeException("Download or parse high quality material Excel failed: " + e.getMessage(), e);
        }
    }

    private void saveFromResponse(HttpResponse response, String cookieStr) throws Exception {
        if (!response.isOk()) {
            throw new RuntimeException("Metric download failed: " + response.body());
        }
        String contentType = response.header("Content-Type");
        if (contentType != null && contentType.contains("application/json")) {
            JSONObject json = JSONObject.parseObject(response.body());
            String url = firstString(json, null, "url", "data.url", "data.download_url", "data.downloadUrl", "download_url", "downloadUrl");
            if (url == null) {
                Integer code = json.getInteger("code");
                String msg = json.getString("msg");
                if (Integer.valueOf(406).equals(code)) {
                    System.err.println("WARNING: 巨量方舟业务提示：当前登录账号没有该政策的洞察任务权限，或 policy_id/激励任务参数不匹配。原始提示：" + msg);
                    throw new RuntimeException("巨量方舟业务提示：" + msg + "。当前未下载到 Excel，数据库未执行覆盖入库。");
                }
                if (Integer.valueOf(0).equals(code)) {
                    throw new RuntimeException("Metric download request succeeded but response has no Excel stream or download url. Please capture the subsequent real file download request after metric_show.");
                }
                throw new RuntimeException("Metric download returned JSON without url, code=" + code + ", msg=" + msg + ", body=" + response.body());
            }
            try (HttpResponse fileResponse = HttpRequest.get(url)
                    .header("Cookie", cookieStr)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                    .header("Connection", "close")
                    .timeout(120000)
                    .execute()) {
                saveFromResponse(fileResponse, cookieStr);
            }
            return;
        }
        try (InputStream inputStream = response.bodyStream()) {
            overwriteAll(readRows(inputStream));
        }
    }

    private String buildPayload() {
        if (System.currentTimeMillis() >= 0) {
            return buildMetricShowPayload();
        }
        String reportName = "chuan_chuan_high_quality_material_" + LocalDate.now() + ".xlsx";
        String payload = """
                {
                  "reportName": "[REPORT_NAME]",
                  "operator": "and",
                  "filters": [
                    {
                      "field": {
                        "name": "agent_access_info"
                      },
                      "filter_operator": "equal",
                      "value": "杭州三达德科技有限公司"
                    },
                    {
                      "field": {
                        "name": "access_type"
                      },
                      "filter_operator": "equal",
                      "value": 1
                    },
                    {
                      "field": {
                        "name": "policy_id"
                      },
                      "filter_operator": "equal",
                      "value": "135"
                    },
                    {
                      "field": {
                        "name": "active_incentive_id"
                      },
                      "filter_operator": "equal",
                      "value": "138"
                    },
                    {
                      "field": {
                        "name": "incentive_id"
                      },
                      "filter_operator": "equal",
                      "value": "138"
                    },
                    {
                      "field": {
                        "name": "env"
                      },
                      "filter_operator": "equal",
                      "value": "online"
                    }
                  ]
                }
                """
                .replace("[REPORT_NAME]", reportName);
        JSONObject json = JSONObject.parseObject(payload);
        json.getJSONArray("filters").getJSONObject(0).put("value", "\u676d\u5dde\u4e09\u8fbe\u5fb7\u79d1\u6280\u6709\u9650\u516c\u53f8");
        return json.toJSONString();
    }

    private String buildMetricShowPayload() {
        JSONObject payload = new JSONObject();
        JSONObject dataQuery = new JSONObject();
        JSONObject filters = new JSONObject();
        JSONArray filterItems = new JSONArray();

        filterItems.add(buildEqualFilter("agent_access_info", "\u676d\u5dde\u4e09\u8fbe\u5fb7\u79d1\u6280\u6709\u9650\u516c\u53f8"));
        filterItems.add(buildEqualFilter("access_type", 1));
        filterItems.add(buildEqualFilter("policy_id", "135"));
        filterItems.add(buildEqualFilter("env", "online"));

        filters.put("operator", "and");
        filters.put("filters", filterItems);
        dataQuery.put("metric_filter", new JSONArray());
        dataQuery.put("filters", filters);
        dataQuery.put("limit", 100000);
        dataQuery.put("offset", 0);
        payload.put("data_query", dataQuery);
        return payload.toJSONString();
    }

    private JSONObject buildEqualFilter(String fieldName, Object value) {
        JSONObject filter = new JSONObject();
        JSONObject field = new JSONObject();
        field.put("name", fieldName);
        filter.put("field", field);
        filter.put("filter_operator", "equal");
        filter.put("value", value);
        return filter;
    }

    private String normalizeMetricPayload(String payload) {
        JSONObject json = JSONObject.parseObject(payload);
        JSONObject dataQuery = json.getJSONObject("data_query");
        if (dataQuery == null) {
            return payload;
        }
        JSONObject filters = dataQuery.getJSONObject("filters");
        if (filters != null) {
            JSONArray filterItems = filters.getJSONArray("filters");
            if (filterItems != null) {
                for (int i = 0; i < filterItems.size(); i++) {
                    JSONObject filter = filterItems.getJSONObject(i);
                    JSONObject field = filter == null ? null : filter.getJSONObject("field");
                    if (field != null && "agent_access_info".equals(field.getString("name"))) {
                        filter.put("value", "\u676d\u5dde\u4e09\u8fbe\u5fb7\u79d1\u6280\u6709\u9650\u516c\u53f8");
                    }
                }
            }
        }
        dataQuery.put("limit", 100000);
        dataQuery.put("offset", 0);
        return json.toJSONString();
    }

    private List<ChuanChuanHighQualityMaterialEntity> readRows(ExcelReader reader) {
        List<ChuanChuanHighQualityMaterialEntity> list = new ArrayList<>();
        List<Map<String, Object>> rows = reader.readAll();
        return readRows(rows);
    }

    private List<ChuanChuanHighQualityMaterialEntity> readRows(InputStream inputStream) {
        return readRows(ChuanChuanExcelRowReader.readFirstSheet(inputStream));
    }

    private List<ChuanChuanHighQualityMaterialEntity> readRows(List<Map<String, Object>> rows) {
        List<ChuanChuanHighQualityMaterialEntity> list = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            ChuanChuanHighQualityMaterialEntity entity = new ChuanChuanHighQualityMaterialEntity();
            entity.setAdvertiserId(toText(firstHeader(row, "\u6295\u653e\u8d26\u6237ID")));
            entity.setCustomerName(toText(firstHeader(row, "\u5ba2\u6237\u4fe1\u606f\uff08\u540d\u79f0\uff09")));
            entity.setCustomerId(toText(firstHeader(row, "\u5ba2\u6237\u4fe1\u606f\uff08ID\uff09")));
            entity.setAgentName(toText(firstHeader(row, "\u4ee3\u7406\u4fe1\u606f\uff08\u540d\u79f0\uff09")));
            entity.setAgentId(toText(firstHeader(row, "\u4ee3\u7406\u4fe1\u606f\uff08ID\uff09")));
            entity.setAgentGroupName(toText(firstHeader(row, "\u4ee3\u7406\u5546\u96c6\u56e2\u540d\u79f0")));
            entity.setMaterialId(toText(firstHeader(row, "\u7d20\u6750id")));
            entity.setAgentCompanyName(toText(firstHeader(row, "\u4ee3\u7406\u516c\u53f8\u4fe1\u606f\uff08\u540d\u79f0\uff09")));
            entity.setAgentCompanyId(toText(firstHeader(row, "\u4ee3\u7406\u516c\u53f8\u4fe1\u606f\uff08ID\uff09")));
            entity.setCustomerGroupName(toText(firstHeader(row, "\u5ba2\u6237\u96c6\u56e2\uff08\u540d\u79f0\uff09")));
            entity.setCustomerGroupId(toText(firstHeader(row, "\u5ba2\u6237\u96c6\u56e2\uff08ID\uff09")));
            entity.setIsHighQuality(toText(firstHeader(row, "\u662f\u5426\u5343\u5ddd\u4f18\u8d28\u7d20\u6750")));
            entity.setHighQualityPerformance(toDouble(firstHeader(row, "\u975e\u6536\u4f18\u8d28\u7d20\u6750\u7ade\u4ef7\u4e1a\u7ee9")));
            entity.setIsStarHighQuality(toText(firstHeader(row, "\u662f\u5426\u4f18\u8d28&\u661f\u56fe\u7d20\u6750")));
            entity.setStarHighQualityPerformance(toDouble(firstHeader(row, "\u975e\u6536\u4f18\u8d28&\u661f\u56fe\u7d20\u6750\u7ade\u4ef7\u4e1a\u7ee9")));
            if (entity.getAdvertiserId() != null || entity.getMaterialId() != null) {
                list.add(entity);
            }
        }
        return list;
    }

    private void overwriteAll(List<ChuanChuanHighQualityMaterialEntity> list) {
        if (list == null || list.isEmpty()) {
            log("Sync returned empty dataset. Skipping database overwrite to prevent data loss.");
            return;
        }
        this.remove(QueryWrapper.create().ge(ChuanChuanHighQualityMaterialEntity::getId, 0L));
        if (!list.isEmpty()) {
            this.saveBatch(list, 1000);
        }
    }

    private int syncOneAdvertiser(String accessToken, String advertiserId) {
        List<ChuanChuanHighQualityMaterialEntity> entityList = new ArrayList<>();
        int page = 1;
        while (true) {
            JSONObject response;
            try {
                response = OceanEngineClient.queryMaterialAttributesByGet(
                        accessToken,
                        advertiserId,
                        ACCOUNT_TYPE,
                        Collections.singletonList(HIGH_QUALITY_LABEL),
                        page,
                        DEFAULT_PAGE_SIZE
                );
            } catch (Exception e) {
                throw new RuntimeException("Query high quality material failed, advertiserId=" + advertiserId, e);
            }
            checkOceanEngineResponse(response, advertiserId);
            JSONObject data = response.getJSONObject("data");
            JSONArray rows = extractRows(data);
            for (int i = 0; i < rows.size(); i++) {
                JSONObject row = rows.getJSONObject(i);
                if (row != null) {
                    entityList.add(buildEntity(advertiserId, row));
                }
            }
            if (!hasNextPage(data, page, DEFAULT_PAGE_SIZE, rows.size())) {
                break;
            }
            page++;
        }
        removeTodaySnapshot(advertiserId);
        if (!entityList.isEmpty()) {
            this.saveBatch(entityList, 500);
        }
        return entityList.size();
    }

    private ChuanChuanHighQualityMaterialEntity buildEntity(String advertiserId, JSONObject row) {
        ChuanChuanHighQualityMaterialEntity entity = new ChuanChuanHighQualityMaterialEntity();
        entity.setAdvertiserId(firstString(row, advertiserId, "advertiser_id", "advertiserId", "account_id"));
        entity.setCustomerName(firstString(row, null, "customer_name", "customerName", "customer_info.name", "customer.name"));
        entity.setCustomerId(firstString(row, null, "customer_id", "customerId", "customer_info.id", "customer.id"));
        entity.setAgentName(firstString(row, null, "agent_name", "agentName", "agent_info.name", "agent.name"));
        entity.setAgentId(firstString(row, null, "agent_id", "agentId", "agent_info.id", "agent.id"));
        entity.setAgentGroupName(firstString(row, null, "agent_group_name", "agentGroupName", "agent_group.name"));
        entity.setMaterialId(firstString(row, null, "material_id", "materialId", "file_id", "video_id", "id", "material.id"));
        entity.setAgentCompanyName(firstString(row, null, "agent_company_name", "agentCompanyName", "agent_company.name"));
        entity.setAgentCompanyId(firstString(row, null, "agent_company_id", "agentCompanyId", "agent_company.id"));
        entity.setCustomerGroupName(firstString(row, null, "customer_group_name", "customerGroupName", "customer_group.name"));
        entity.setCustomerGroupId(firstString(row, null, "customer_group_id", "customerGroupId", "customer_group.id"));
        entity.setIsHighQuality(firstString(row, null, "is_high_quality", "isHighQuality", "is_ecp_high_quality_material"));
        entity.setHighQualityPerformance(firstDouble(row, "high_quality_performance", "ecp_high_quality_material_performance", "non_charge_high_quality_bidding_performance", "bid_performance", "stat_cost"));
        entity.setIsStarHighQuality(firstString(row, null, "is_star_high_quality", "isStarHighQuality", "is_star_high_quality_material"));
        entity.setStarHighQualityPerformance(firstDouble(row, "star_high_quality_performance", "star_high_quality_material_performance", "non_charge_star_high_quality_bidding_performance"));
        return entity;
    }

    private void removeTodaySnapshot(String advertiserId) {
        LocalDate today = LocalDate.now();
        Date start = Date.from(today.atStartOfDay(ZoneId.systemDefault()).toInstant());
        Date end = Date.from(today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant());
        this.remove(QueryWrapper.create()
                .eq(ChuanChuanHighQualityMaterialEntity::getAdvertiserId, advertiserId)
                .ge(ChuanChuanHighQualityMaterialEntity::getCreateTime, start)
                .lt(ChuanChuanHighQualityMaterialEntity::getCreateTime, end));
    }

    private void checkOceanEngineResponse(JSONObject response, String advertiserId) {
        if (response == null) {
            throw new RuntimeException("OceanEngine response is empty, advertiserId=" + advertiserId);
        }
        Integer code = response.getInteger("code");
        if (code != null && code != 0) {
            String message = response.getString("message");
            if (message == null) {
                message = response.getString("msg");
            }
            throw new RuntimeException("OceanEngine response error, advertiserId=" + advertiserId + ", code=" + code + ", message=" + message);
        }
    }

    private JSONArray extractRows(JSONObject data) {
        if (data == null) {
            return new JSONArray();
        }
        JSONArray rows = data.getJSONArray("list");
        if (rows == null) {
            rows = data.getJSONArray("materials");
        }
        if (rows == null) {
            rows = data.getJSONArray("items");
        }
        return rows == null ? new JSONArray() : rows;
    }

    private boolean hasNextPage(JSONObject data, int page, int pageSize, int rowCount) {
        if (data == null) {
            return false;
        }
        JSONObject pageInfo = data.getJSONObject("page_info");
        if (pageInfo == null) {
            pageInfo = data.getJSONObject("pageInfo");
        }
        if (pageInfo != null) {
            Boolean hasMore = pageInfo.getBoolean("has_more");
            if (hasMore == null) {
                hasMore = pageInfo.getBoolean("hasMore");
            }
            if (hasMore != null) {
                return hasMore;
            }
            Integer totalPage = pageInfo.getInteger("total_page");
            if (totalPage == null) {
                totalPage = pageInfo.getInteger("totalPage");
            }
            if (totalPage != null) {
                return page < totalPage;
            }
            Integer totalNumber = pageInfo.getInteger("total_number");
            if (totalNumber == null) {
                totalNumber = pageInfo.getInteger("totalCount");
            }
            if (totalNumber != null) {
                return page * pageSize < totalNumber;
            }
        }
        return rowCount >= pageSize;
    }

    private String firstString(JSONObject row, String defaultValue, String... keys) {
        for (String key : keys) {
            Object value = readPath(row, key);
            if (value == null) {
                continue;
            }
            String text = String.valueOf(value).trim();
            if (!text.isEmpty()) {
                return text;
            }
        }
        return defaultValue;
    }

    private Double firstDouble(JSONObject row, String... keys) {
        for (String key : keys) {
            Object value = readPath(row, key);
            if (value == null) {
                continue;
            }
            try {
                return Double.valueOf(String.valueOf(value).replace(",", ""));
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    private Object readPath(JSONObject row, String key) {
        if (!key.contains(".")) {
            return row.get(key);
        }
        String[] parts = key.split("\\.");
        Object current = row;
        for (String part : parts) {
            if (!(current instanceof JSONObject currentJson)) {
                return null;
            }
            current = currentJson.get(part);
        }
        return current;
    }

    private String toText(Object value) {
        if (value == null) {
            return null;
        }
        String text;
        if (value instanceof Number) {
            text = new BigDecimal(value.toString()).stripTrailingZeros().toPlainString();
        } else {
            text = String.valueOf(value).trim();
            if (text.matches("[-+]?\\d+(\\.\\d+)?[eE][-+]?\\d+")) {
                try {
                    text = new BigDecimal(text).stripTrailingZeros().toPlainString();
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (text.isBlank() || "-".equals(text)) {
            return null;
        }
        return text;
    }

    private Double toDouble(Object value) {
        String text = toText(value);
        if (text == null) {
            return null;
        }
        try {
            return Double.valueOf(text.replace(",", ""));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private Object firstHeader(Map<String, Object> row, String header) {
        return row.get(header);
    }

    private static class SniffedCredential {
        String cookieStr = "";
        String lastUrl = "";
        String metricUrl = "";
        String metricPayload = "";
    }
}
