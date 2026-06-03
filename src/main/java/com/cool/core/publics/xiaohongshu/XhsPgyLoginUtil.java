package com.cool.core.publics.xiaohongshu;

import com.microsoft.playwright.*;
import com.microsoft.playwright.options.Cookie;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.WaitForSelectorState;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

public class XhsPgyLoginUtil {

    private static final String COOKIE_FILE = "pgy_cookies.json";
    private static final String LOGIN_URL = "https://pgy.xiaohongshu.com/";
    private static final String HOME_URL = "https://pgy.xiaohongshu.com/";
    private static final String EMAIL = "pugongying202411@163.com";
    private static final String PASSWORD = "Sdd123456";


    /**
     * 获取可用 Cookie Header（自动复用 / 自动登录）
     */
    public static String getValidCookieHeader() {
        try (Playwright playwright = Playwright.create()) {

            Browser browser = playwright.chromium().launch(
                    new BrowserType.LaunchOptions().setHeadless(true)
            );
//            Browser browser = playwright.chromium().launch(
//                    new BrowserType.LaunchOptions()
//                            .setHeadless(false)   // 👈 关键
//                            .setSlowMo(300)       // 👈 每一步慢 300ms，方便看
//            );


            BrowserContext context = browser.newContext();
            Page page = context.newPage();

            // ① 尝试加载 Cookie
            if (Files.exists(Paths.get(COOKIE_FILE))) {
                loadCookies(context, COOKIE_FILE);

                page.navigate(HOME_URL);

                // 判断 cookie 是否有效（能否进入首页）
                if (page.url().contains("login")) {
                    System.out.println("❌ Cookie 已过期，开始重新登录...");
                    loginAndSaveCookies(page);
                } else {
                    System.out.println("✅ Cookie 登录成功，无需重新登录");
//                    loginAndSaveCookies(page);
                }
            } else {
                System.out.println("🔄 没有 Cookie 文件，开始首次登录...");
                loginAndSaveCookies(page);
            }

            // 构建 Cookie Header
            String cookieHeader = buildCookieHeader(context);
            browser.close();

            return cookieHeader;

        } catch (Exception e) {
            e.printStackTrace();
        }

        return null;
    }

    /**
     * 执行登录蒲公英平台（账号密码）
     */
    private static void loginAndSaveCookies(Page page) throws IOException {

        // 打开首页
        page.navigate(LOGIN_URL);

        // 等 DOM 即可
        page.waitForLoadState(LoadState.DOMCONTENTLOADED);

        // 给前端动画一点时间（小红书必须）
        page.waitForTimeout(1500);


        Locator loginButton = page.locator("button.login-btn_important");

        loginButton.waitFor(new Locator.WaitForOptions()
                .setTimeout(15000)
                .setState(WaitForSelectorState.VISIBLE));

        loginButton.click(new Locator.ClickOptions().setForce(true));


        // ====== 2) 切换“账号登录”Tab ======
        Locator loginTab = page.locator("div.css-1r2f04i:has-text('账号登录')").first();
        loginTab.waitFor(new Locator.WaitForOptions()
                .setState(WaitForSelectorState.VISIBLE));
        loginTab.click();

        // ====== 3) 输入邮箱 ======
        Locator emailInput = page.locator("input[name='email'][placeholder='邮箱']").first();
        emailInput.waitFor(new Locator.WaitForOptions()
                .setState(WaitForSelectorState.VISIBLE));
        emailInput.fill(EMAIL);

        // ====== 4) 输入密码 ======
        Locator pwdInput = page.locator("input[name='password'][placeholder='密码']").first();
        pwdInput.waitFor(new Locator.WaitForOptions()
                .setState(WaitForSelectorState.VISIBLE));
        pwdInput.fill(PASSWORD);

        // ====== 5) 点击“登录” ======
        Locator confirmButton = page.locator("button.beer-login-btn:has-text('登 录')").first();
        confirmButton.waitFor(new Locator.WaitForOptions()
                .setState(WaitForSelectorState.VISIBLE));
        confirmButton.click();

        // 等到登录成功（等待首页跳转或接口完成）
        page.waitForLoadState(LoadState.DOMCONTENTLOADED);
        page.waitForTimeout(1500);

        // ====== 6) 保存 Cookie ======
        saveCookies(page.context(), COOKIE_FILE);
        System.out.println("🍪 蒲公英 Cookie 已保存");
    }


    /**
     * 保存 Cookie（格式与 Playwright JSON 完全一致）
     */
    private static void saveCookies(BrowserContext context, String path) throws IOException {
        List<Cookie> cookies = context.cookies();
        String json = new Gson().toJson(cookies);
        Files.write(Paths.get(path), json.getBytes());
    }

    /**
     * 加载 Cookie
     */
    private static void loadCookies(BrowserContext context, String path) throws IOException {
        String json = Files.readString(Paths.get(path));
        Type type = new TypeToken<List<Cookie>>() {}.getType();
        List<Cookie> cookies = new Gson().fromJson(json, type);
        context.addCookies(cookies);
    }

    /**
     * 构建 Cookie Header 用于请求接口
     */
    private static String buildCookieHeader(BrowserContext context) {

        StringBuilder sb = new StringBuilder();

        for (Cookie cookie : context.cookies()) {
            sb.append(cookie.name).append("=")
                    .append(cookie.value).append("; ");
        }

        return sb.toString();
    }
}
