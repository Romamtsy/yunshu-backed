package com.cool.core.publics.xiaohongshu;

import com.microsoft.playwright.*;
import com.microsoft.playwright.options.Cookie;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.microsoft.playwright.options.LoadState;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

public class XhsLoginUtil {

    private static final String COOKIE_FILE = "cookies.json";
    private static final String LOGIN_URL = "https://partner.xiaohongshu.com/login";
    private static final String HOME_URL = "https://partner.xiaohongshu.com";
    private static final String EMAIL = "honglei.hu@sddtech.cn";
    private static final String PASSWORD = "Sdd20251117";
//    private static final String EMAIL = "honglei.hu@sddtech.cn";
//    private static final String PASSWORD = "Sdd20251117";

    /**
     * 获取可用的 Cookie Header（自动登录、复用、刷新）
     */
    public static String getValidCookieHeader() {
        try (Playwright playwright = Playwright.create()) {
            Browser browser = playwright.chromium().launch(
                    new BrowserType.LaunchOptions().setHeadless(true) // 设为 true 用于定时任务
            );

            BrowserContext context = browser.newContext();
            Page page = context.newPage();

            // 优先加载 Cookie
            if (Files.exists(Paths.get(COOKIE_FILE))) {
                loadCookies(context, COOKIE_FILE);
                page.navigate(HOME_URL);
                page.waitForLoadState(LoadState.NETWORKIDLE);

                if (page.url().contains("login")) {
                    System.out.println("[XHS] Cookie 已失效，重新登录...");
                    loginAndSaveCookies(page);
                } else {
                    System.out.println("[XHS] ✅ 复用 Cookie 登录成功");
                }
            } else {
                System.out.println("[XHS] 未检测到 Cookie 文件，执行首次登录...");
                loginAndSaveCookies(page);
            }

            // 获取 Cookie Header
            String cookieHeader = buildCookieHeader(context);
            browser.close();
            return cookieHeader;

        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    /** 登录并保存 Cookie */
    private static void loginAndSaveCookies(Page page) throws IOException {
        page.navigate(LOGIN_URL);
        page.waitForSelector("input[placeholder='请输入邮箱']");
        page.fill("input[placeholder='请输入邮箱']", EMAIL);
        page.fill("input[placeholder='请输入密码']", PASSWORD);
        page.click("button:has-text('登录')");
        page.waitForLoadState(LoadState.NETWORKIDLE);
        page.waitForTimeout(5000);

        saveCookies(page.context(), COOKIE_FILE);
        System.out.println("[XHS] ✅ Cookie 已保存到文件");
    }

    /** 保存 Cookie 到文件 */
    private static void saveCookies(BrowserContext context, String path) throws IOException {
        List<Cookie> cookies = context.cookies();
        String json = new Gson().toJson(cookies);
        Files.write(Paths.get(path), json.getBytes());
    }

    /** 从文件加载 Cookie */
    private static void loadCookies(BrowserContext context, String path) throws IOException {
        String json = Files.readString(Paths.get(path));
        Type type = new TypeToken<List<Cookie>>() {}.getType();
        List<Cookie> cookies = new Gson().fromJson(json, type);
        context.addCookies(cookies);
    }

    /** 生成标准 Cookie Header */
    private static String buildCookieHeader(BrowserContext context) {
        StringBuilder cookieHeader = new StringBuilder();
        for (Cookie cookie : context.cookies()) {
            cookieHeader.append(cookie.name).append("=").append(cookie.value).append("; ");
        }
        return cookieHeader.toString();
    }

    /** 乘风平台的cookie*/
    /** 乘风平台的cookie*/
    public static String getChengfengToken() {
        try (Playwright playwright = Playwright.create()) {
            Browser browser = playwright.chromium().launch(
                    new BrowserType.LaunchOptions().setHeadless(true)
            );
            BrowserContext context = browser.newContext();
            Page page = context.newPage();

            try {
                // 加载 cookie
                if (Files.exists(Paths.get(COOKIE_FILE))) {
                    loadCookies(context, COOKIE_FILE);
                }

                // 打开子账号列表页
                page.navigate("https://partner.xiaohongshu.com/partner/subAccount-list");
                page.waitForLoadState(LoadState.NETWORKIDLE);
                page.waitForTimeout(1000);

                // 如果跳到登录页 → 自动登录
                if (page.url().contains("login")) {
                    System.out.println("🔄 Cookie 失效，正在重新登录...");
                    loginAndSaveCookies(page);

                    // 登录后重新访问
                    page.navigate("https://partner.xiaohongshu.com/partner/subAccount-list");
                    page.waitForLoadState(LoadState.NETWORKIDLE);
                    page.waitForTimeout(1000);
                }

                removeOverlays(page);

                System.out.println("👉 定位 '跳转' 按钮...");

                Locator jumpBtn = page.locator(
                        "td span:has-text(\"跳转\"):has(span.--size-icon-small)"
                ).first();

                // ========== ⭐ 新增：按钮找不到 → 判断是不是登录页 → 自动登录再重试 ==========
                try {
                    jumpBtn.waitFor(new Locator.WaitForOptions().setTimeout(5000));
                } catch (Exception waitErr) {

                    System.out.println("⚠ 未找到跳转按钮，检测是否跳回登录页...");

                    if (page.url().contains("login")) {
                        System.out.println("🔄 页面处于登录页，执行重新登录...");

                        loginAndSaveCookies(page);

                        // 再次打开子账号列表页
                        page.navigate("https://partner.xiaohongshu.com/partner/subAccount-list");
                        page.waitForLoadState(LoadState.NETWORKIDLE);
                        page.waitForTimeout(1500);

                        removeOverlays(page);

                        // 再试一次寻找跳转按钮
                        jumpBtn = page.locator(
                                "td span:has-text(\"跳转\"):has(span.--size-icon-small)"
                        ).first();

                        try {
                            jumpBtn.waitFor(new Locator.WaitForOptions().setTimeout(6000));
                        } catch (Exception finalErr) {
                            System.out.println("❌ 再次找不到跳转按钮，截图并退出");
                            saveErrorScreenshot(page, "jump_not_found_after_retry.png");
                            throw finalErr;
                        }

                    } else {
                        System.out.println("❌ 页面不是登录页，但跳转按钮不存在，截图");
                        saveErrorScreenshot(page, "jump_not_found_non_login.png");
                        throw waitErr;
                    }
                }

                // ========== ⭐ 正常流程继续 ==========
                System.out.println("🖱 Hover 按钮...");
                jumpBtn.hover();
                page.waitForTimeout(800);

                System.out.println("👉 点击 '乘风平台'...");
                Locator cfBtn = page.locator("span:has-text(\"乘风平台\")").first();
                try {
                    cfBtn.click();
                } catch (Exception clickErr) {
                    System.out.println("❌ 无法点击 '乘风平台'，已截图");
                    saveErrorScreenshot(page, "click_cf_error.png");
                    throw clickErr;
                }

                // 等跳转进入乘风平台
                page.waitForLoadState(LoadState.NETWORKIDLE);
                page.waitForTimeout(2000);

                removeCfMask(page);
                page.waitForTimeout(2000);

                // 提取 token
                List<Cookie> cookies = context.cookies();
                for (Cookie c : cookies) {
                    if (c.name.equals("access-token-chengfeng.xiaohongshu.com")) {
                        System.out.println("🎯 乘风 token = " + c.value);
                        return c.value;
                    }
                }

                System.out.println("⚠ 未找到乘风平台 token");
                saveErrorScreenshot(page, "token_not_found.png");
                return null;

            } catch (Exception e) {
                System.out.println("❌ getChengfengToken 过程异常，已自动截图");
                saveErrorScreenshot(page, "unknown_error.png");
                throw e;
            }

        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }


    private static void removeOverlays(Page page) {
        String js = """
        const all = document.querySelectorAll("*");
        all.forEach(node => {
            let cls = "";
            try {
                cls = String(node.className || node.getAttribute("class") || "").toLowerCase();
            } catch(e) {}
            const style = window.getComputedStyle(node);
            if (
                cls.includes("tour") ||
                cls.includes("guide") ||
                cls.includes("mask") ||
                cls.includes("overlay") ||
                parseInt(style.zIndex) > 999 ||
                style.position === "fixed"
            ) {
                try { node.remove(); } catch(e){}
            }
        });
        """;
        page.evaluate(js);
        System.out.println("🧹 已清除遮罩层");
    }

    private static void removeCfMask(Page newPage) {
        String js = """
        const selectors = [
            '.driver-overlay',
            '.driver-popover',
            '.driver-popover-next-btn',
            '.driver-popover-close-btn',
            '.driver-highlighted-element',
            '.driver-stage',
            '.driver-hole',
            '.driver-fix-stacking',
            '.driver-position-relative'
        ];
        selectors.forEach(sel => {
            document.querySelectorAll(sel).forEach(n => {
                try { n.remove(); } catch(e){}
            });
        });
        """;
        newPage.evaluate(js);
        System.out.println("🧹 已清除乘风平台蒙版");
    }


    private static void saveErrorScreenshot(Page page, String name) {
        try {
            String dir = "E:/playwright-error/";
            Files.createDirectories(Paths.get(dir)); // 自动创建文件夹

            String filePath = dir + name;
            page.screenshot(new Page.ScreenshotOptions()
                    .setPath(Paths.get(filePath))
                    .setFullPage(true)
            );

            System.out.println("📸 已保存错误截图 → " + filePath);

        } catch (Exception ex) {
            System.out.println("❌ 截图失败: " + ex.getMessage());
        }
    }




}
