package com.cool.modules.oceanengine.service.impl;

import com.microsoft.playwright.options.WaitForSelectorState;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.cool.core.publics.feishu.GetAppAccessToken;
import com.cool.modules.oceanengine.service.OceanEngineRpaService;
import com.microsoft.playwright.*;
import com.microsoft.playwright.options.BoundingBox;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.WaitUntilState;
import org.apache.poi.ss.usermodel.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.File;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

@Service
public class OceanEngineRpaServiceImpl implements OceanEngineRpaService {

    // 飞书表格配置
    private static final String SPREADSHEET_TOKEN = "SCqPsoalQhgkCutLOFTc6qRAnlf";
    private static final String SHEET_ID = "RPhImT";
    private static final int FEISHU_WRITE_CHUNK_SIZE = 5000;
    private static final int FEISHU_CLEAR_DATA_ROWS = 20000;
    private static final String OCEANENGINE_DOWNLOAD_URL = "https://agent.oceanengine.com/admin/download";
    private static final int REPORT_READY_TIMEOUT_MINUTES = 30;
    private static final int REPORT_POLL_INTERVAL_SECONDS = 15;
    private static final LocalDate FEISHU_DATE_SERIAL_EPOCH = LocalDate.of(1899, 12, 30);
    private final AtomicBoolean rpaRunning = new AtomicBoolean(false);

    @Override
    public void executeRpaFlow() {
        if (!rpaRunning.compareAndSet(false, true)) {
            System.out.println("OceanEngine RPA is already running, skip this trigger.");
            return;
        }

        System.out.println("====== 开始执行巨量引擎 RPA 自动化流程 ======");
        Path downloadedFile = null;
        try {
            downloadedFile = downloadOceanEngineReport();
            if (downloadedFile != null && downloadedFile.toFile().exists()) {
                System.out.println("文件下载成功，开始解析数据：" + downloadedFile.toAbsolutePath());
                List<List<Object>> records = processReport(downloadedFile.toFile());
                System.out.println("成功提取 " + records.size() + " 条数据，准备写入飞书...");
                if (!records.isEmpty()) {
                    writeToFeishu(records);
                }
            } else {
                System.out.println("文件下载失败，流程结束。");
            }
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            // 如需清理下载的临时文件，可以在此处执行
            // if (downloadedFile != null) downloadedFile.toFile().delete();
            rpaRunning.set(false);
        }
        System.out.println("====== 巨量引擎 RPA 自动化流程结束 ======");
    }

    @Scheduled(cron = "0 50 9 * * ?", zone = "Asia/Shanghai")
    public void executeDailyRpaFlow() {
        System.out.println("Scheduled OceanEngine RPA trigger fired at 09:50 Asia/Shanghai.");
        executeRpaFlow();
    }

    private Path downloadOceanEngineReport() {
        try (Playwright playwright = Playwright.create()) {
            // 使用用户数据目录保存登录态 Cookie 等信息
            Path userDataDir = Paths.get("oceanengine_browser_data");
            BrowserType.LaunchPersistentContextOptions options = new BrowserType.LaunchPersistentContextOptions()
                    .setHeadless(false) // 关闭无头模式，方便首次登录扫码及观察
                    .setViewportSize(1920, 1080);

            BrowserContext context = playwright.chromium().launchPersistentContext(userDataDir, options);
            Page page = context.newPage();
            // 设置长一点的超时时间（比如 2 分钟），给手动扫码登录留出时间
            page.setDefaultTimeout(120000);

            System.out.println("正在访问登录页面...");
            page.navigate("https://agent.oceanengine.com/login",
                    new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
            
            page.waitForTimeout(3000);
            System.out.println("当前页面 URL: " + page.url());

            // 如果当前在登录页，进行登录操作
            if (page.url().contains("login") || page.url().contains("sso") || page.url().contains("account")) {
                System.out.println("检测到当前处于登录页，开始尝试自动填充账号密码...");
                try {
                    page.waitForLoadState(LoadState.DOMCONTENTLOADED);
                    Page loggedInPage = findLoggedInPage(context);
                    if (loggedInPage != null) {
                        page = loggedInPage;
                        System.out.println("Already logged in, skip login click. URL: " + page.url());
                    } else {
                        Locator accountInput = page.locator("input[type='text'], input[placeholder*='\u8d26\u53f7'], input[placeholder*='\u90ae\u7bb1'], input[placeholder*='account'], input[placeholder*='email']").first();
                        if (accountInput.isVisible(new Locator.IsVisibleOptions().setTimeout(3000))) {
                            accountInput.fill("xiang.feng@sddtech.cn");
                            accountInput.evaluate("e => e.dispatchEvent(new Event('input', { bubbles: true }))");
                            System.out.println("Filled account input.");
                        }

                        loggedInPage = waitForLoggedInPage(context, 5);
                        if (loggedInPage != null) {
                            page = loggedInPage;
                            System.out.println("Logged in after account fill. URL: " + page.url());
                        } else {
                            Locator pwdInput = page.locator("input[type='password']").first();
                            if (pwdInput.isVisible(new Locator.IsVisibleOptions().setTimeout(3000))) {
                                pwdInput.fill("Sdd-123456");
                                pwdInput.evaluate("e => e.dispatchEvent(new Event('input', { bubbles: true }))");
                                System.out.println("Filled password input.");
                            }

                            loggedInPage = waitForLoggedInPage(context, 5);
                            if (loggedInPage != null) {
                                page = loggedInPage;
                                System.out.println("Logged in after password fill. URL: " + page.url());
                            } else {
                                Locator protocolCheckbox = page.locator("text=\u6211\u5df2\u9605\u8bfb\u5e76\u540c\u610f").first();
                                if (protocolCheckbox.isVisible(new Locator.IsVisibleOptions().setTimeout(3000))) {
                                    protocolCheckbox.click(new Locator.ClickOptions().setTimeout(3000));
                                    System.out.println("Checked protocol checkbox.");
                                }

                                loggedInPage = waitForLoggedInPage(context, 5);
                                if (loggedInPage != null) {
                                    page = loggedInPage;
                                    System.out.println("Logged in after protocol check. URL: " + page.url());
                                } else {
                                    Locator loginBtn = page.locator("button:has-text('\u767b\u5f55'), .login-button, button[type='submit']").first();
                                    if (loginBtn.isVisible(new Locator.IsVisibleOptions().setTimeout(3000)) && loginBtn.isEnabled(new Locator.IsEnabledOptions().setTimeout(3000))) {
                                        loginBtn.click(new Locator.ClickOptions().setTimeout(5000));
                                        System.out.println("Clicked login button.");
                                    } else {
                                        System.out.println("Login button is not clickable yet; start polling current URL.");
                                    }
                                }
                            }
                        }
                    }
                } catch (Exception e) {
                    System.out.println("自动填充账号密码过程出错（可能需手动处理）：" + e.getMessage());
                }
 
                System.out.println("=========== 等待登录完成 ===========");
                System.out.println("若遇到滑块验证码或弹窗广告，请在弹出的浏览器中手动处理！");
                System.out.println("脚本将挂起最长 2 分钟，等待您完成登录跳转到后台...");
                
                // 轮询检测 URL，直到进入后台（支持多标签页检测）
                boolean loginSuccess = false;
                for (int i = 0; i < 60; i++) {
                    try {
                        Page loggedInPage = findLoggedInPage(context);
                        if (loggedInPage != null) {
                            page = loggedInPage;
                            loginSuccess = true;
                            System.out.println("Detected logged-in backend page. URL: " + page.url());
                            break;
                        }
                    } catch (Exception ignored) {
                    }
                    try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
                }

                if (!loginSuccess) {
                    System.out.println("登录超时，未检测到进入后台（homepage 或 cost），流程结束。");
                    return null;
                }
                
                System.out.println("检测到已进入后台，登录成功！");
                page.waitForLoadState(LoadState.DOMCONTENTLOADED);
            }

            // 登录成功后，再强行跳转到目标消耗页面
            System.out.println("正在通过 JS 跳转到消耗报表页面...");
            try {
                // 使用 window.location.href 模拟页面内跳转，避免直接 navigate 触发服务端的连接重置
                page.evaluate("window.location.href = 'https://agent.oceanengine.com/admin/fundModule/flowQuery/cost'");
                
                // 等待 URL 变化，超时时间设为 15 秒
                page.waitForURL("**/admin/fundModule/flowQuery/cost**", 
                        new Page.WaitForURLOptions().setTimeout(15000));
                System.out.println("JS 跳转成功，已到达消耗报表页面！");
            } catch (Exception e) {
                System.out.println("JS 跳转未完全成功或超时，尝试常规 navigate 备用...");
                try {
                    page.navigate("https://agent.oceanengine.com/admin/fundModule/flowQuery/cost",
                            new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
                } catch (Exception ex) {
                    System.out.println("常规 navigate 依然失败: " + ex.getMessage());
                    throw ex; // 重新抛出以终止流程
                }
            }
            
            page.waitForTimeout(5000);
            System.out.println("页面加载完毕，继续执行后续步骤！");
                


            // --- 核心业务逻辑点击 ---
            // 视巨量引擎当前最新的 DOM 结构，这里可能需要调整 Selector，先采用尽量宽泛的 text 匹配
            System.out.println("设置汇总粒度：分日");
            page.locator("text=汇总粒度").click();
            page.waitForTimeout(1000); // 增加微小停顿，避免快速点击导致下拉框没展开
            page.locator("text=分日").first().click();

            // 注：日期选择器“3.18-至今”较为复杂，若默认就是这个范围则无需点击。
            // 若需要点击，通常是：
            // page.locator("日期选择框选择器").click();
            // 填入 2024-03-18 等。此处暂时保留占位，可根据实际页面调整
            // 自动选取日期范围：2026-03-18 至 至今（昨天的日期）
            System.out.println("Step Date: set report date range to 2026-03-18 through yesterday.");
            java.time.LocalDate startDate = java.time.LocalDate.of(2026, 3, 18);
            java.time.LocalDate endDate = java.time.LocalDate.now().minusDays(1);
            setOceanEngineDateRange(page, startDate, endDate);

            System.out.println("Step 1: hover export tool button and click export entry.");


            // Hover the toolbar icon first, then click the export entry that appears.
            page.waitForLoadState(LoadState.DOMCONTENTLOADED);
            page.waitForTimeout(2000);
            if (!clickOceanEngineExportButton(page)) {
                throw new RuntimeException("Cannot find or click OceanEngine export button; report table header may not be loaded.");
            }
            page.waitForTimeout(800);
            System.out.println("Step 2: wait for custom columns dialog and click its export button.");
            clickExportConfirmIfPresent(page);
            java.time.LocalDateTime exportSubmittedAt = java.time.LocalDateTime.now().minusMinutes(2);
            // Go to download center only after the export task is submitted.
            System.out.println("Step 3: go to download center after export task is submitted.");
            page = waitForReportReadyInDownloadCenter(context, page, exportSubmittedAt);
            if (page == null) {
                System.out.println("Report generation timed out; please retry later.");
                System.out.println("鎶ヨ〃鐢熸垚瓒呮椂锛岃绋嶅悗閲嶈瘯");
                return null;
            }

            // 轮询等待任务状态为“任务完成”（或“成功”）
            System.out.println("等待报表生成...");
            boolean isFinished = true;
            for (int i = 0; !isFinished && i < 15; i++) {
                // 同样，这里的 .task-status-class 只是占位，需替换为真实的 class 或通过 text 判断
                // 例如：page.locator("text=成功").isVisible()
                String pageText = page.locator("body").innerText();
                if (pageText.contains("完成") || pageText.contains("成功")) {
                    isFinished = true;
                    break;
                }
                page.waitForTimeout(5000);
                page.reload();
            }

            if (!isFinished) {
                System.out.println("报表生成超时，请稍后重试");
                return null;
            }

            System.out.println("报表已生成，开始定位第一条最新任务并下载...");
            final Page finalPage = page;
            Download download = finalPage.waitForDownload(() -> {
                Locator downloadAction = findVisibleDownloadAction(finalPage);
                if (downloadAction != null) {
                    downloadAction.scrollIntoViewIfNeeded();
                    downloadAction.click();
                    return;
                }
                Locator downloadBtn = finalPage.locator("button:has-text('下载')").first();
                downloadBtn.scrollIntoViewIfNeeded();
                downloadBtn.click();
            });

            File downloadDir = new File("downloads");
            if (!downloadDir.exists()) {
                downloadDir.mkdirs();
            }
            Path filePath = Paths.get("downloads", download.suggestedFilename());
            download.saveAs(filePath);
            System.out.println("✅ 报表成功下载并保存至: " + filePath.toAbsolutePath());
            
            context.close();
            return filePath;
        } catch (Exception e) {
            System.err.println("Playwright 执行异常：" + e.getMessage());
            e.printStackTrace();
            return null;
        }
    }

    private Page waitForReportReadyInDownloadCenter(BrowserContext context, Page page,
                                                     java.time.LocalDateTime exportSubmittedAt) {
        long deadline = System.currentTimeMillis() + REPORT_READY_TIMEOUT_MINUTES * 60L * 1000L;
        int attempt = 1;

        while (System.currentTimeMillis() < deadline) {
            try {
                page = openDownloadCenter(context, page);
                page.waitForLoadState(LoadState.DOMCONTENTLOADED,
                        new Page.WaitForLoadStateOptions().setTimeout(30000));

                String pageText = page.locator("body").innerText(new Locator.InnerTextOptions().setTimeout(10000));
                Locator downloadAction = findVisibleDownloadAction(page);
                if (downloadAction != null && pageText.contains("\u4efb\u52a1\u5b8c\u6210")) {
                    System.out.println("Download center report is ready after polling attempt " + attempt + ".");
                    return page;
                }

                System.out.println("Report is still being generated. Poll attempt " + attempt
                        + ", body has task completed: " + pageText.contains("\u4efb\u52a1\u5b8c\u6210")
                        + ", download action visible: " + (downloadAction != null)
                        + ", next check in " + REPORT_POLL_INTERVAL_SECONDS + " seconds.");
                if (pageText.contains("\u4efb\u52a1\u5931\u8d25") || pageText.contains("\u5931\u8d25")) {
                    System.out.println("Download center shows a failed task. Page text snippet: "
                            + pageText.substring(0, Math.min(pageText.length(), 300)));
                    return null;
                }
            } catch (PlaywrightException e) {
                System.out.println("Download center polling recovered from Playwright page issue: " + e.getMessage());
                page = null;
            }

            sleepSeconds(REPORT_POLL_INTERVAL_SECONDS);
            attempt++;
        }

        return null;
    }

    private Page openDownloadCenter(BrowserContext context, Page page) {
        page = ensureUsablePage(context, page);
        if (!page.url().contains("/admin/download")) {
            page.navigate(OCEANENGINE_DOWNLOAD_URL,
                    new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED).setTimeout(30000));
        }
        return page;
    }

    private Page ensureUsablePage(BrowserContext context, Page page) {
        if (page != null && !page.isClosed()) {
            return page;
        }
        for (Page existingPage : context.pages()) {
            if (!existingPage.isClosed()) {
                return existingPage;
            }
        }
        return context.newPage();
    }

    private Locator findVisibleDownloadAction(Page page) {
        Locator downloadAction = page.locator(
                "a:has-text('\u4e0b\u8f7d'), button:has-text('\u4e0b\u8f7d')").first();
        try {
            if (downloadAction.isVisible(new Locator.IsVisibleOptions().setTimeout(3000))) {
                return downloadAction;
            }
        } catch (PlaywrightException ignored) {
        }
        return null;
    }

    private Locator findVisibleDownloadAction(Locator scope) {
        Locator downloadAction = scope.locator(
                "a:has-text('\u4e0b\u8f7d'), button:has-text('\u4e0b\u8f7d')").first();
        try {
            if (downloadAction.isVisible(new Locator.IsVisibleOptions().setTimeout(3000))) {
                return downloadAction;
            }
        } catch (PlaywrightException ignored) {
        }
        return null;
    }

    private Locator findLatestDownloadAction(Page page) {
        Locator latestTaskRow = findLatestTaskRow(page);
        Locator downloadAction = latestTaskRow == null ? null : findVisibleDownloadAction(latestTaskRow);
        if (downloadAction != null) {
            return downloadAction;
        }
        return findVisibleDownloadAction(page);
    }

    private Locator findLatestTaskRow(Page page) {
        Locator latestTaskByStatus = page.locator(".download-center-status").first()
                .locator("xpath=ancestor::*[contains(., '\u4e0b\u8f7d')][1]");
        try {
            if (latestTaskByStatus.isVisible(new Locator.IsVisibleOptions().setTimeout(3000))) {
                return latestTaskByStatus;
            }
        } catch (PlaywrightException ignored) {
        }
        Locator latestTaskRow = page.locator(".download-center-status").first()
                .locator("xpath=ancestor::*[.//*[contains(@class,'download-center-status')] and .//*[normalize-space()='下载']][1]");
        try {
            if (latestTaskRow.isVisible(new Locator.IsVisibleOptions().setTimeout(3000))) {
                return latestTaskRow;
            }
        } catch (PlaywrightException ignored) {
        }
        latestTaskRow = page.locator("tbody tr").first();
        try {
            if (latestTaskRow.isVisible(new Locator.IsVisibleOptions().setTimeout(3000))) {
                return latestTaskRow;
            }
        } catch (PlaywrightException ignored) {
        }
        return null;
    }

    private String getLatestDownloadTaskText(Page page) {
        try {
            Object text = page.evaluate("() => {"
                    + "const status = document.querySelector('.download-center-status');"
                    + "if (!status) return '';"
                    + "let node = status;"
                    + "for (let i = 0; node && i < 8; i++, node = node.parentElement) {"
                    + "  const txt = (node.innerText || '').trim();"
                    + "  if (txt.includes('\\u4e0b\\u8f7d') && /\\d{4}-\\d{2}-\\d{2}\\s+\\d{2}:\\d{2}:\\d{2}/.test(txt)) return txt;"
                    + "}"
                    + "return (status.innerText || '').trim();"
                    + "}");
            return String.valueOf(text == null ? "" : text);
        } catch (PlaywrightException ignored) {
            return "";
        }
    }

    private boolean isCurrentExportTask(String rowText, java.time.LocalDateTime exportSubmittedAt) {
        java.util.regex.Matcher matcher = Pattern.compile("(\\d{4}-\\d{2}-\\d{2})\\s+(\\d{2}:\\d{2}:\\d{2})")
                .matcher(rowText);
        if (!matcher.find()) {
            return false;
        }
        java.time.LocalDateTime taskCreatedAt = java.time.LocalDateTime.parse(
                matcher.group(1) + "T" + matcher.group(2));
        return !taskCreatedAt.isBefore(exportSubmittedAt);
    }

    private void sleepSeconds(int seconds) {
        try {
            Thread.sleep(seconds * 1000L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted while waiting for report generation.", e);
        }
    }

    private Page waitForLoggedInPage(BrowserContext context, int seconds) {
        for (int i = 0; i < seconds; i++) {
            Page page = findLoggedInPage(context);
            if (page != null) {
                return page;
            }
            try {
                Thread.sleep(1000);
            } catch (InterruptedException ignored) {
            }
        }
        return null;
    }

    private Page findLoggedInPage(BrowserContext context) {
        for (Page p : context.pages()) {
            try {
                String currentUrl = p.url();
                if (isOceanEngineBackendUrl(currentUrl)) {
                    return p;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private boolean isOceanEngineBackendUrl(String url) {
        if (url == null) {
            return false;
        }
        // 核心修复：只要进入了后台目录，且不在登录页，就判定成功，放行跳转！
        return url.contains("agent.oceanengine.com/admin") && !url.contains("/login");
    }

    /**
     * 根据业务逻辑：点击汇总粒度右侧的日期组件，通过切换月份按钮完美选中 2026-03-18 至 昨天的日期
     */
    /**
     * 完美修复版：动态计算“至今（昨天）”，严格等待弹窗后切月，精准选中 3.18 - 至今
     */
    /**
     * 完美修复版：动态计算“至今（昨天）”，严格等待弹窗后切月，精准选中 3.18 - 至今
     */
    /**
     * 完美闭环版：先定右侧5月结束日子，再点 < 按钮退回3月选18，范围绝不错乱
     */
    /**
     * 严格无错版：修复空格定位缺陷，限定弹窗范围，死磕 < > 进行双面板月份和日期锁定
     */
    /**
     * 完结撒花版：严格依据用户提供的 DevTools 截图类名编写，绝对精准点击
     */
    /**
     * 圆满无瑕版：严格区分 << 与 <，增加月份断言与红色预警机制
     */
    private void setOceanEngineDateRange(Page page, java.time.LocalDate startDate, java.time.LocalDate endDate) {
        System.out.println("====== Starting Refactored Date Range Flow (Natural Order) ======");
        try {
            int startDay = startDate.getDayOfMonth();
            int endDay = endDate.getDayOfMonth();

            Locator dateRangeBox = page.locator(".byted-date-picker .byted-popover-trigger, .byted-date-picker").first();
            dateRangeBox.click();
            page.waitForSelector(".byted-date-container", new Page.WaitForSelectorOptions()
                    .setState(WaitForSelectorState.VISIBLE)
                    .setTimeout(5000));

            Locator datePickerPopover = page.locator(".byted-popover-wrapper")
                    .filter(new Locator.FilterOptions().setHas(page.locator(".byted-date-container")))
                    .last();
            Locator leftDateView = datePickerPopover.locator(".byted-date-view.byted-date-position-start").first();
            Locator leftMonthTitle = leftDateView.locator(".byted-date-nav-center").first();
            Locator prevMonthBtn = leftDateView.locator(".byted-date-nav-prev .byted-icon-left, .byted-icon-left, .byted-date-nav-prev").last();

            boolean isMarchReady = false;
            for (int clickCount = 1; clickCount <= 5; clickCount++) {
                String currentLeftMonth = leftMonthTitle.innerText();
                if (currentLeftMonth.contains("3月") || currentLeftMonth.contains(" 3 ")) {
                    isMarchReady = true;
                    break;
                }

                System.out.println("Stepping back to previous month. Iteration: " + clickCount + " (Current: " + currentLeftMonth + ")");
                prevMonthBtn.scrollIntoViewIfNeeded();
                BoundingBox prevMonthBox = prevMonthBtn.boundingBox();
                if (prevMonthBox == null) {
                    throw new RuntimeException("Cannot get previous-month arrow bounds from the OceanEngine date picker.");
                }

                page.mouse().click(prevMonthBox.x + prevMonthBox.width / 2, prevMonthBox.y + prevMonthBox.height / 2);
                page.waitForTimeout(1000);
                if (leftMonthTitle.innerText().equals(currentLeftMonth)) {
                    prevMonthBtn.dispatchEvent("mousedown");
                    prevMonthBtn.dispatchEvent("mouseup");
                    prevMonthBtn.dispatchEvent("click");
                    page.waitForTimeout(1000);
                }

                String updatedLeftMonth = leftMonthTitle.innerText();
                if (updatedLeftMonth.contains("3月") || updatedLeftMonth.contains(" 3 ")) {
                    isMarchReady = true;
                    break;
                }
            }

            if (!isMarchReady) {
                throw new RuntimeException("Assertion Failed: Left calendar panel stuck on " + leftMonthTitle.innerText()
                        + " after maximum backtracking retries.");
            }

            System.out.println("March is active. Clicking Start Date: " + startDay);
            Locator startCell = exactVisibleDayCell(leftDateView, startDate);
            startCell.click();
            page.waitForTimeout(800);

            Locator rightDateView = datePickerPopover.locator(".byted-date-view.byted-date-position-end").first();
            Locator rightMonthTitle = rightDateView.locator(".byted-date-nav-center").first();
            Locator nextMonthBtn = rightDateView.locator(".byted-date-nav-next .byted-icon-right").first();
            boolean isEndMonthReady = isExpectedMonthTitle(rightMonthTitle.innerText(), endDate);
            for (int clickCount = 1; !isEndMonthReady && clickCount <= 5; clickCount++) {
                String currentRightMonth = rightMonthTitle.innerText();
                System.out.println("Advancing right view to end month. Iteration: " + clickCount + " (Current: " + currentRightMonth + ")");
                nextMonthBtn.scrollIntoViewIfNeeded();
                nextMonthBtn.dispatchEvent("mousedown");
                nextMonthBtn.dispatchEvent("mouseup");
                nextMonthBtn.dispatchEvent("click");
                page.waitForTimeout(1000);

                if (rightMonthTitle.innerText().equals(currentRightMonth)) {
                    BoundingBox nextMonthBox = nextMonthBtn.boundingBox();
                    if (nextMonthBox == null) {
                        throw new RuntimeException("Cannot get next-month arrow bounds from the OceanEngine date picker.");
                    }
                    page.mouse().click(nextMonthBox.x + nextMonthBox.width / 2, nextMonthBox.y + nextMonthBox.height / 2);
                    page.waitForTimeout(1000);
                }

                isEndMonthReady = isExpectedMonthTitle(rightMonthTitle.innerText(), endDate);
            }

            if (!isEndMonthReady) {
                throw new RuntimeException("Assertion Failed: Right calendar panel did not reach " + endDate.getYear() + "-"
                        + endDate.getMonthValue() + " before end-date selection. Current: " + rightMonthTitle.innerText());
            }

            System.out.println("Clicking End Date: " + endDay);
            Locator endCell = exactVisibleDayCell(rightDateView, endDate);
            endCell.click();
            page.waitForTimeout(1000);

            page.keyboard().press("Escape");
            page.waitForTimeout(1500);
            System.out.println("✅ Date Range locked successfully via Natural Interactive Flow.");
        } catch (Exception e) {
            System.err.println("Critical failure during date generation flow truncation execution.");
            throw e;
        }
    }

    private Locator exactVisibleDayCell(Locator dateView, java.time.LocalDate date) {
        int day = date.getDayOfMonth();
        int firstDayOffset = date.withDayOfMonth(1).getDayOfWeek().getValue() - 1;
        int currentMonthGridIndex = firstDayOffset + day - 1;
        Locator visibleCells = dateView.locator(".byted-date-item:visible");
        if (visibleCells.count() > currentMonthGridIndex) {
            Locator currentMonthCell = visibleCells.nth(currentMonthGridIndex);
            if (String.valueOf(day).equals(currentMonthCell.innerText().trim())) {
                return currentMonthCell;
            }
        }

        Pattern exactDayText = Pattern.compile("^\\s*" + day + "\\s*$");
        Locator dayCell = dateView.locator(".byted-date-item:visible")
                .filter(new Locator.FilterOptions().setHasText(exactDayText));
        if (dayCell.count() != 1) {
            throw new RuntimeException("Expected exactly one visible OceanEngine day cell for " + day
                    + " but found " + dayCell.count() + ". Grid index check was " + currentMonthGridIndex + ".");
        }
        return dayCell.first();
    }

    private boolean isExpectedMonthTitle(String monthTitle, java.time.LocalDate targetDate) {
        return monthTitle.contains(targetDate.getYear() + "年")
                && monthTitle.contains(targetDate.getMonthValue() + "月");
    }

    private Map<String, Double> locateDateRangePicker(Page page) {
        Object rectObj = page.evaluate("() => {"
                + "const visible = (el) => {"
                + "  const r = el.getBoundingClientRect();"
                + "  const s = window.getComputedStyle(el);"
                + "  return r.width > 0 && r.height > 0 && s.display !== 'none' && s.visibility !== 'hidden' && Number(s.opacity || 1) > 0;"
                + "};"
                + "const boxLike = (el) => {"
                + "  const r = el.getBoundingClientRect();"
                + "  const text = (el.innerText || el.textContent || el.value || '').trim();"
                + "  return visible(el) && r.top >= 60 && r.top <= 220 && r.left >= 180 && r.left <= 760 && r.width >= 260 && r.width <= 460 && r.height >= 28 && r.height <= 60 && text.includes('2026-') && text.includes('~');"
                + "};"
                + "const nodes = Array.from(document.querySelectorAll('.arco-range-picker,[class*=range][class*=picker],div,span,label,button'));"
                + "const summaryText = '\\u6c47\\u603b\\u7c92\\u5ea6';"
                + "const summary = nodes.map(el => ({ el, r: el.getBoundingClientRect(), text: (el.innerText || el.textContent || '').trim() }))"
                + "  .filter(o => visible(o.el) && o.text.includes(summaryText) && o.r.top >= 60 && o.r.top <= 220)"
                + "  .sort((a, b) => (a.r.width * a.r.height) - (b.r.width * b.r.height))[0];"
                + "let best = null;"
                + "if (summary) {"
                + "  best = nodes.filter(boxLike).map(el => ({ el, r: el.getBoundingClientRect() }))"
                + "    .filter(o => o.r.left > summary.r.right && Math.abs((o.r.top + o.r.height / 2) - (summary.r.top + summary.r.height / 2)) < 25)"
                + "    .sort((a, b) => a.r.left - b.r.left)[0]?.el || null;"
                + "}"
                + "if (!best) best = nodes.filter(boxLike).sort((a, b) => {"
                + "  const ar = a.getBoundingClientRect();"
                + "  const br = b.getBoundingClientRect();"
                + "  return ar.left - br.left;"
                + "})[0];"
                + "if (!best) {"
                + "  const dateText = Array.from(document.querySelectorAll('div,span,label,button')).find(n => visible(n) && (n.innerText || n.textContent || '').includes('\\u65e5\\u671f\\u8303\\u56f4') && n.getBoundingClientRect().top >= 60 && n.getBoundingClientRect().top <= 220);"
                + "  for (let p = dateText; p && p !== document.body; p = p.parentElement) { if (boxLike(p)) { best = p; break; } }"
                + "}"
                + "if (!best) return null;"
                + "const r = best.getBoundingClientRect();"
                + "return { left: r.left, top: r.top, width: r.width, height: r.height, x: r.left + r.width / 2, y: r.top + r.height / 2 };"
                + "}");
        if (!(rectObj instanceof Map)) {
            throw new RuntimeException("Cannot locate date range picker by its visible box.");
        }
        Map<?, ?> raw = (Map<?, ?>) rectObj;
        Map<String, Double> rect = new HashMap<>();
        rect.put("left", numberFromMap(raw, "left"));
        rect.put("top", numberFromMap(raw, "top"));
        rect.put("width", numberFromMap(raw, "width"));
        rect.put("height", numberFromMap(raw, "height"));
        rect.put("x", numberFromMap(raw, "x"));
        rect.put("y", numberFromMap(raw, "y"));
        System.out.println("Date range picker rect: " + rect);
        return rect;
    }

    private void clickCalendarNavByPickerAnchor(Page page, Map<String, Double> picker, boolean prev) {
        double popupLeft = picker.get("left");
        double popupTop = picker.get("top") + picker.get("height") + 6;
        double x = popupLeft + (prev ? 154 : 606);
        double y = popupTop + 24;
        System.out.println("Click calendar nav " + (prev ? "prev" : "next") + " at " + x + "," + y);
        page.mouse().click(x, y);
    }

    private void clickDateRangeStartInput(Page page, Map<String, Double> picker) {
        double x = picker.get("left") + Math.max(90, picker.get("width") * 0.35);
        double y = picker.get("top") + picker.get("height") / 2;
        page.mouse().click(x, y);
    }

    private void clickCalendarDayByPickerAnchor(Page page, java.time.LocalDate date, java.time.YearMonth visibleMonth, boolean leftPanel, Map<String, Double> picker) {
        if (!java.time.YearMonth.from(date).equals(visibleMonth)) {
            throw new RuntimeException("Cannot click day because visible month mismatch. date=" + date + ", visibleMonth=" + visibleMonth + ", panel=" + (leftPanel ? "left" : "right"));
        }

        double popupLeft = picker.get("left");
        double popupTop = picker.get("top") + picker.get("height") + 6;
        double panelLeft = popupLeft + (leftPanel ? 100 : 382);
        double firstColCenterX = panelLeft + 28;
        double firstRowCenterY = popupTop + 92;
        double colWidth = 39.2;
        double rowHeight = 30.2;

        java.time.LocalDate firstDay = date.withDayOfMonth(1);
        int firstDayColumn = firstDay.getDayOfWeek().getValue() % 7;
        int zeroBased = firstDayColumn + date.getDayOfMonth() - 1;
        int row = zeroBased / 7;
        int col = zeroBased % 7;

        double x = firstColCenterX + col * colWidth;
        double y = firstRowCenterY + row * rowHeight;
        System.out.println("Click calendar day " + date + " on " + (leftPanel ? "left" : "right") + " panel at " + x + "," + y);
        page.mouse().click(x, y);
    }

    private String readDateRangeText(Page page) {
        Object textObj = page.evaluate("() => {"
                + "const visible = (el) => {"
                + "  const r = el.getBoundingClientRect();"
                + "  const s = window.getComputedStyle(el);"
                + "  return r.width > 0 && r.height > 0 && s.display !== 'none' && s.visibility !== 'hidden';"
                + "};"
                + "const nodes = Array.from(document.querySelectorAll('div,span,label,input,button'));"
                + "const el = nodes.find(n => visible(n) && (n.innerText || n.textContent || n.value || '').includes('2026-') && (n.innerText || n.textContent || n.value || '').includes('~'));"
                + "return el ? (el.innerText || el.textContent || el.value || '').trim() : null;"
                + "}");
        return textObj == null ? null : String.valueOf(textObj);
    }

    private boolean tryDirectDateRangeInput(Page page, Locator dateRangeBox, java.time.LocalDate startDate, java.time.LocalDate endDate) {
        String startText = startDate.toString();
        String endText = endDate.toString();
        String rangeText = startText + " ~ " + endText;
        System.out.println("尝试直接写入日期范围，绕开日历翻月按钮: " + rangeText);

        try {
            dateRangeBox.click();
            page.keyboard().press("Control+A");
            page.keyboard().type(rangeText);
            page.keyboard().press("Enter");
            page.waitForTimeout(1200);

            String currentText = readDateRangeText(page);
            if (dateRangeTextMatched(currentText, startText, endText)) {
                page.keyboard().press("Escape");
                page.waitForTimeout(800);
                System.out.println("✅ 直接键盘输入日期范围成功: " + currentText);
                return true;
            }

            Object jsFilled = page.evaluate("([startText, endText, rangeText]) => {"
                    + "const visible = (el) => {"
                    + "  const r = el.getBoundingClientRect();"
                    + "  const s = window.getComputedStyle(el);"
                    + "  return r.width > 0 && r.height > 0 && s.display !== 'none' && s.visibility !== 'hidden';"
                    + "};"
                    + "const setValue = (input, value) => {"
                    + "  const proto = input instanceof HTMLTextAreaElement ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;"
                    + "  const setter = Object.getOwnPropertyDescriptor(proto, 'value')?.set;"
                    + "  if (setter) setter.call(input, value); else input.value = value;"
                    + "  input.dispatchEvent(new Event('input', { bubbles: true }));"
                    + "  input.dispatchEvent(new Event('change', { bubbles: true }));"
                    + "};"
                    + "const inputs = Array.from(document.querySelectorAll('.byted-date-picker input,.byted-popover-wrapper input,input'))"
                    + "  .filter(input => visible(input) && !input.disabled && !input.readOnly);"
                    + "if (inputs.length >= 2) {"
                    + "  setValue(inputs[0], startText);"
                    + "  setValue(inputs[1], endText);"
                    + "  inputs[1].focus();"
                    + "  return true;"
                    + "}"
                    + "if (inputs.length === 1) {"
                    + "  setValue(inputs[0], rangeText);"
                    + "  inputs[0].focus();"
                    + "  return true;"
                    + "}"
                    + "return false;"
                    + "}", Arrays.asList(startText, endText, rangeText));

            if (Boolean.TRUE.equals(jsFilled)) {
                page.keyboard().press("Enter");
                page.waitForTimeout(1200);
                currentText = readDateRangeText(page);
                if (dateRangeTextMatched(currentText, startText, endText)) {
                    page.keyboard().press("Escape");
                    page.waitForTimeout(800);
                    System.out.println("✅ JS 写入日期范围成功: " + currentText);
                    return true;
                }
            }

            System.out.println("直接写入日期范围未生效，继续使用日历面板选择。当前识别文本: " + currentText);
            return false;
        } catch (Exception e) {
            System.out.println("直接写入日期范围失败，继续使用日历面板选择。原因: " + e.getMessage());
            return false;
        }
    }

    private boolean dateRangeTextMatched(String text, String startText, String endText) {
        if (text == null) {
            return false;
        }
        return text.contains(startText) && text.contains(endText);
    }

    private boolean clickOceanEngineExportButton(Page page) {
        for (int attempt = 0; attempt < 16; attempt++) {
            Map<String, Double> point = hoverAroundOceanEngineExportArea(page, attempt);
            page.waitForTimeout(600);

            if (clickVisibleExportEntry(page)) {
                System.out.println("Clicked the hovered export entry.");
                return true;
            }

            if (point != null && clickExportToolIconAtPoint(page, point)) {
                System.out.println("Clicked export tool icon at point: " + point);
                return true;
            }

            page.waitForTimeout(500);
        }

        return false;
    }

    private boolean clickVisibleExportEntry(Page page) {
        String exportText = "\u5bfc\u51fa";
        String[] selectors = {
                ".arco-trigger-popup:visible button:has-text(\"" + exportText + "\")",
                ".arco-trigger-popup:visible [role='menuitem']:has-text(\"" + exportText + "\")",
                ".arco-trigger-popup:visible :text-is(\"" + exportText + "\")",
                "button.state-driver-channel-ocean-list-export-btn:visible",
                ".byted-popover:visible button:has-text(\"" + exportText + "\")",
                ".byted-popover:visible [role='menuitem']:has-text(\"" + exportText + "\")"
        };

        for (String selector : selectors) {
            try {
                Locator locator = page.locator(selector);
                int count = Math.min(locator.count(), 10);
                for (int i = count - 1; i >= 0; i--) {
                    Locator item = locator.nth(i);
                    if (item.isVisible()) {
                        item.click(new Locator.ClickOptions().setForce(true).setTimeout(5000));
                        System.out.println("Clicked export entry by selector: " + selector);
                        if (waitForCustomColumnsDialog(page, 3000)) {
                            return true;
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }

        try {
            Object clicked = page.evaluate("() => {"
                    + "const exportText = '\\u5bfc\\u51fa';"
                    + "const visible = (el) => {"
                    + "  const r = el.getBoundingClientRect();"
                    + "  const s = window.getComputedStyle(el);"
                    + "  return r.width > 0 && r.height > 0 && s.display !== 'none' && s.visibility !== 'hidden' && Number(s.opacity || 1) > 0;"
                    + "};"
                    + "const inModal = (el) => !!el.closest('.arco-modal,.arco-drawer,[role=\\\"dialog\\\"]');"
                    + "const nodes = Array.from(document.querySelectorAll('.arco-trigger-popup button,.arco-trigger-popup [role=\\\"menuitem\\\"],.byted-popover button,.byted-popover [role=\\\"menuitem\\\"]'));"
                    + "const target = nodes.reverse().find(el => visible(el) && !inModal(el) && (el.innerText || el.textContent || '').trim() === exportText);"
                    + "if (!target) return false;"
                    + "const clickable = target.closest('button,[role=\\\"button\\\"],a') || target;"
                    + "clickable.click();"
                    + "return true;"
                    + "}");
            return Boolean.TRUE.equals(clicked) && waitForCustomColumnsDialog(page, 3000);
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean clickExportToolIconAtPoint(Page page, Map<String, Double> point) {
        try {
            double x = point.getOrDefault("x", 0D);
            double y = point.getOrDefault("y", 0D);
            page.mouse().move(x, y);
            page.waitForTimeout(250);
            page.mouse().click(x, y);
            return waitForCustomColumnsDialog(page, 3000);
        } catch (Exception ignored) {
            return false;
        }
    }

    private Map<String, Double> hoverAroundOceanEngineExportArea(Page page, int attempt) {
        try {
            page.keyboard().press("Escape");
        } catch (Exception ignored) {
        }

        Object pointObj = null;
        try {
            pointObj = page.evaluate("() => {"
                    + "const visible = (el) => {"
                    + "  const r = el.getBoundingClientRect();"
                    + "  const s = window.getComputedStyle(el);"
                    + "  return r.width > 0 && r.height > 0 && s.display !== 'none' && s.visibility !== 'hidden' && Number(s.opacity || 1) > 0;"
                    + "};"
                    + "const table = Array.from(document.querySelectorAll('table,.arco-table,.arco-table-container')).find(visible);"
                    + "const tableTop = table ? table.getBoundingClientRect().top : 260;"
                    + "const minY = Math.max(120, tableTop - 80);"
                    + "const maxY = Math.max(260, tableTop + 20);"
                    + "const nodes = Array.from(document.querySelectorAll('button,[role=\\\"button\\\"],.arco-btn,.arco-icon,svg,i,span,div'));"
                    + "const candidates = nodes.map(el => ({ el, r: el.getBoundingClientRect(), text: (el.innerText || el.textContent || '').trim() }))"
                    + "  .filter(o => visible(o.el))"
                    + "  .filter(o => o.r.left > window.innerWidth * 0.72 && o.r.top >= minY && o.r.top <= maxY)"
                    + "  .filter(o => o.r.width >= 16 && o.r.width <= 90 && o.r.height >= 16 && o.r.height <= 90)"
                    + "  .filter(o => !o.text || o.text.length <= 4)"
                    + "  .sort((a, b) => a.r.left - b.r.left);"
                    + "if (!candidates.length) return null;"
                    + "const o = candidates[Math.min(" + attempt + ", candidates.length - 1)];"
                    + "return { x: o.r.left + o.r.width / 2, y: o.r.top + o.r.height / 2, count: candidates.length };"
                    + "}");
        } catch (Exception ignored) {
        }

        double[][] fallbackPoints = {
                {1664, 220}, {1714, 220}, {1754, 220}, {1624, 220},
                {1664, 245}, {1714, 245}, {1754, 245}, {1624, 245}
        };

        try {
            if (pointObj instanceof Map) {
                Map<?, ?> point = (Map<?, ?>) pointObj;
                double hoverX = numberFromMap(point, "x");
                double hoverY = numberFromMap(point, "y");
                page.mouse().move(hoverX, hoverY);
                page.waitForTimeout(350);
                page.mouse().move(hoverX + 1, hoverY + 1);
                Map<String, Double> result = new HashMap<>();
                result.put("x", hoverX);
                result.put("y", hoverY);
                return result;
            }

            double[] point = fallbackPoints[attempt % fallbackPoints.length];
            page.mouse().move(point[0], point[1]);
            page.waitForTimeout(350);
            page.mouse().move(point[0] + 1, point[1] + 1);
            Map<String, Double> result = new HashMap<>();
            result.put("x", point[0]);
            result.put("y", point[1]);
            return result;
        } catch (Exception ignored) {
        }
        return null;
    }

    private double numberFromMap(Map<?, ?> map, String key) {
        Object value = map.get(key);
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        if (value == null) {
            return 0;
        }
        return Double.parseDouble(String.valueOf(value));
    }

    private boolean waitForCustomColumnsDialog(Page page, int timeoutMs) {
        String customColumnsText = "\u81ea\u5b9a\u4e49\u5217";
        try {
            page.waitForFunction("(text) => {"
                            + "const visible = (el) => {"
                            + "  const r = el.getBoundingClientRect();"
                            + "  const s = window.getComputedStyle(el);"
                            + "  return r.width > 0 && r.height > 0 && s.display !== 'none' && s.visibility !== 'hidden' && Number(s.opacity || 1) > 0;"
                            + "};"
                            + "const dialogs = Array.from(document.querySelectorAll('.arco-modal,.arco-drawer,.byted-modal,.byted-drawer,[role=\"dialog\"]'));"
                            + "return dialogs.some(el => visible(el) && (el.innerText || el.textContent || '').includes(text));"
                            + "}",
                    customColumnsText,
                    new Page.WaitForFunctionOptions().setTimeout(timeoutMs));
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void clickExportConfirmIfPresent(Page page) {
        String exportText = "\u5bfc\u51fa";
        String customColumnsText = "\u81ea\u5b9a\u4e49\u5217";
        try {
            if (!waitForCustomColumnsDialog(page, 15000)) {
                throw new RuntimeException("custom columns dialog did not appear");
            }

            System.out.println("Custom columns dialog appeared, confirm export...");
            Object clicked = page.evaluate("(text) => {"
                    + "const visible = (el) => {"
                    + "  const r = el.getBoundingClientRect();"
                    + "  const s = window.getComputedStyle(el);"
                    + "  return r.width > 0 && r.height > 0 && s.display !== 'none' && s.visibility !== 'hidden' && Number(s.opacity || 1) > 0;"
                    + "};"
                    + "const dialogs = Array.from(document.querySelectorAll('.arco-modal,.arco-drawer,.byted-modal,.byted-drawer,[role=\"dialog\"]'));"
                    + "const dialog = dialogs.reverse().find(el => visible(el) && (el.innerText || el.textContent || '').includes('\\u81ea\\u5b9a\\u4e49\\u5217'));"
                    + "if (!dialog) return false;"
                    + "const buttons = Array.from(dialog.querySelectorAll('button,[role=\"button\"]')).filter(visible);"
                    + "const target = buttons.reverse().find(el => (el.innerText || el.textContent || '').trim() === text);"
                    + "if (!target) return false;"
                    + "target.click();"
                    + "return true;"
                    + "}", exportText);
            if (!Boolean.TRUE.equals(clicked)) {
                throw new RuntimeException("confirm export button in custom columns dialog was not found");
            }
            page.waitForTimeout(1500);
        } catch (Exception e) {
            throw new RuntimeException("Export entry was clicked, but custom columns confirmation dialog was not completed.", e);
        }
    }

    private List<List<Object>> processReport(File file) {
        List<List<Object>> records = new ArrayList<>();
        try (Workbook workbook = WorkbookFactory.create(file)) {
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null) return records;

            Row headerRow = sheet.getRow(0);
            if (headerRow == null) return records;

            Map<String, Integer> columnMap = new HashMap<>();
            for (Cell cell : headerRow) {
                columnMap.put(getCellValueAsString(cell).trim(), cell.getColumnIndex());
            }

            String[] targetColumns = {"时间", "客户名称", "业务平台", "总消耗"};
            for (String targetColumn : targetColumns) {
                if (!columnMap.containsKey(targetColumn)) {
                    throw new RuntimeException("报表缺少必需字段: " + targetColumn);
                }
            }
             
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null) continue;

                List<Object> rowData = new ArrayList<>();
                boolean allEmpty = true;
                for (String col : targetColumns) {
                    Cell cell = row.getCell(columnMap.get(col));
                    String val = getCellValueAsString(cell).trim();
                    rowData.add(val);
                    if (!val.isEmpty()) allEmpty = false;
                }

                if (!allEmpty && isOceanEngineReportDataRow(rowData)) {
                    rowData.set(0, normalizeOceanEngineDate(rowData.get(0)));
                    rowData.set(2, normalizeOceanEngineBusinessPlatform(rowData.get(2)));
                    rowData.set(3, parseOceanEngineAmount(rowData.get(3)));
                    records.add(rowData);
                }
            }
        } catch (Exception e) {
            System.err.println("解析报表发生异常：" + e.getMessage());
            e.printStackTrace();
        }
        return records;
    }

    private boolean isOceanEngineReportDataRow(List<Object> rowData) {
        String time = String.valueOf(rowData.get(0)).trim();
        if (time.isEmpty() || time.contains("合计") || time.contains("总计")) {
            return false;
        }
        return Pattern.compile("\\d{4}[-/.年]\\d{1,2}[-/.月]\\d{1,2}").matcher(time).find();
    }

    private Object normalizeOceanEngineDate(Object value) {
        String text = String.valueOf(value == null ? "" : value).trim();
        if (text.isEmpty()) {
            return "";
        }
        if (text.contains("T")) {
            try {
                return toFeishuDateSerial(LocalDateTime.parse(text).toLocalDate());
            } catch (Exception ignored) {
            }
        }

        java.util.regex.Matcher matcher = Pattern.compile("(\\d{4})\\D+(\\d{1,2})\\D+(\\d{1,2})").matcher(text);
        if (!matcher.find()) {
            return text.replace('-', '/');
        }

        LocalDate date = LocalDate.of(
                Integer.parseInt(matcher.group(1)),
                Integer.parseInt(matcher.group(2)),
                Integer.parseInt(matcher.group(3)));
        return toFeishuDateSerial(date);
    }

    private long toFeishuDateSerial(LocalDate date) {
        return java.time.temporal.ChronoUnit.DAYS.between(FEISHU_DATE_SERIAL_EPOCH, date);
    }

    private String normalizeOceanEngineBusinessPlatform(Object value) {
        String platform = String.valueOf(value == null ? "" : value).trim();
        if ("巨量千川".equals(platform)) {
            return "千川";
        }
        if ("巨量本地推".equals(platform)) {
            return "本地推";
        }
        if ("巨量营销".equals(platform)) {
            return "AD";
        }
        return platform;
    }

    private Object parseOceanEngineAmount(Object value) {
        String text = String.valueOf(value == null ? "" : value).trim();
        if (text.isEmpty()) {
            return "";
        }
        String normalized = text.replace(",", "");
        try {
            return new BigDecimal(normalized);
        } catch (NumberFormatException e) {
            return text;
        }
    }

    private String getCellValueAsString(Cell cell) {
        if (cell == null) return "";
        switch (cell.getCellType()) {
            case STRING:
                return cell.getStringCellValue();
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) {
                    return cell.getLocalDateTimeCellValue().toString();
                }
                // 去除可能的多余小数位
                double value = cell.getNumericCellValue();
                if (value == (long) value) {
                    return String.valueOf((long) value);
                }
                return String.valueOf(value);
            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());
            default:
                return "";
        }
    }

    private void writeToFeishu(List<List<Object>> records) {
        try {
            String token = GetAppAccessToken.GetTenantAccessToken();
            if (token == null || token.isEmpty()) {
                System.err.println("获取飞书 Token 失败！");
                return;
            }

            HttpClient client = HttpClient.newHttpClient();
            int rowsToClear = Math.max(FEISHU_CLEAR_DATA_ROWS, records.size());
            overwriteFeishuRows(client, token, createBlankRows(rowsToClear), 2);
            System.out.println("✅ 已清空飞书数据区 " + SHEET_ID + "!A2:D" + (rowsToClear + 1));

            if (records.isEmpty()) {
                System.out.println("清洗后无可写入数据，保留表头并结束同步。");
                return;
            }

            overwriteFeishuRows(client, token, records, 2);
            applyFeishuColumnFormats(client, token, records.size());
            System.out.println("==== 整个自动化链路全面闭环 ====");
            System.out.println("✅ 纯净四列消耗数据已覆盖写入飞书！成功写入行数: " + records.size());
        } catch (Exception e) {
            System.err.println("同步飞书异常：" + e.getMessage());
            e.printStackTrace();
        }
    }

    private List<List<Object>> createBlankRows(int rowCount) {
        List<List<Object>> blankRows = new ArrayList<>(rowCount);
        for (int i = 0; i < rowCount; i++) {
            blankRows.add(Arrays.asList("", "", "", ""));
        }
        return blankRows;
    }

    private void overwriteFeishuRows(HttpClient client, String token, List<List<Object>> rows, int startRow) throws Exception {
        for (int offset = 0; offset < rows.size(); offset += FEISHU_WRITE_CHUNK_SIZE) {
            int endOffset = Math.min(offset + FEISHU_WRITE_CHUNK_SIZE, rows.size());
            int chunkStartRow = startRow + offset;
            int chunkEndRow = chunkStartRow + (endOffset - offset) - 1;
            String range = SHEET_ID + "!A" + chunkStartRow + ":D" + chunkEndRow;
            writeFeishuRange(client, token, range, new ArrayList<>(rows.subList(offset, endOffset)));
        }
    }

    private void writeFeishuRange(HttpClient client, String token, String range, List<List<Object>> rows) throws Exception {
        String writeUrl = String.format("https://open.feishu.cn/open-apis/sheets/v2/spreadsheets/%s/values",
                SPREADSHEET_TOKEN);
        JSONObject valueRange = new JSONObject();
        valueRange.put("range", range);
        valueRange.put("values", rows);

        JSONObject payload = new JSONObject();
        payload.put("valueRange", valueRange);

        HttpRequest writeRequest = HttpRequest.newBuilder()
                .uri(URI.create(writeUrl))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json; charset=utf-8")
                .PUT(HttpRequest.BodyPublishers.ofString(payload.toJSONString()))
                .build();
        HttpResponse<String> response = client.send(writeRequest, HttpResponse.BodyHandlers.ofString());
        if (!isFeishuSuccess(response)) {
            throw new RuntimeException("覆盖写入飞书范围 " + range + " 失败，状态码: " + response.statusCode()
                    + ", 响应: " + response.body());
        }
    }

    private void applyFeishuColumnFormats(HttpClient client, String token, int rowCount) throws Exception {
        String styleUrl = String.format("https://open.feishu.cn/open-apis/sheets/v2/spreadsheets/%s/styles_batch_update",
                SPREADSHEET_TOKEN);

        for (int offset = 0; offset < rowCount; offset += FEISHU_WRITE_CHUNK_SIZE) {
            int startRow = 2 + offset;
            int endRow = Math.min(rowCount + 1, startRow + FEISHU_WRITE_CHUNK_SIZE - 1);

            List<JSONObject> styles = new ArrayList<>();
            styles.add(createFeishuFormatStyle(SHEET_ID + "!A" + startRow + ":A" + endRow, "yyyy/MM/dd"));
            styles.add(createFeishuFormatStyle(SHEET_ID + "!D" + startRow + ":D" + endRow, "#,##0.00"));

            JSONObject payload = new JSONObject();
            payload.put("data", styles);

            HttpRequest styleRequest = HttpRequest.newBuilder()
                    .uri(URI.create(styleUrl))
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json; charset=utf-8")
                    .PUT(HttpRequest.BodyPublishers.ofString(payload.toJSONString()))
                    .build();
            HttpResponse<String> response = client.send(styleRequest, HttpResponse.BodyHandlers.ofString());
            if (!isFeishuSuccess(response)) {
                throw new RuntimeException("Set Feishu column formats failed, status: " + response.statusCode()
                        + ", response: " + response.body());
            }
        }
    }

    private JSONObject createFeishuFormatStyle(String range, String formatter) {
        JSONObject style = new JSONObject();
        style.put("formatter", formatter);

        JSONObject data = new JSONObject();
        data.put("ranges", Collections.singletonList(range));
        data.put("style", style);
        return data;
    }

    private boolean isFeishuSuccess(HttpResponse<String> response) {
        if (response.statusCode() != 200) {
            return false;
        }
        JSONObject body = JSON.parseObject(response.body());
        return body != null && body.getIntValue("code") == 0;
    }
}
