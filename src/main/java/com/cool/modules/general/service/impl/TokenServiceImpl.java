package com.cool.modules.general.service.impl;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.TypeReference;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.publics.oceanEngine.OceanQianChuanEnum;
import com.cool.core.publics.oceanEngine.OceanADEnum;
import com.cool.core.publics.xiaohongshu.XhsLoginUtil;
import com.cool.core.publics.xiaohongshu.XhsPgyLoginUtil;
import com.cool.modules.base.service.sys.impl.BaseSysUserServiceImpl;
import com.cool.modules.general.entity.TokenEntity;
import com.cool.modules.general.mapper.TokenMapper;
import com.cool.modules.general.service.TokenService;
import com.google.common.net.HttpHeaders;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import okhttp3.*;
import org.springframework.transaction.annotation.Transactional;

import static cn.hutool.core.date.DateTime.now;


import com.cool.core.publics.xiaohongshu.XhsEnum;


/**
 * token模块
 */
@Service
public class TokenServiceImpl extends BaseServiceImpl<TokenMapper, TokenEntity> implements TokenService {

    protected final static String MIME_JSON_STRING = "application/json";
    protected final static MediaType MIME_JSON = MediaType.parse(MIME_JSON_STRING);


    /**
     * 获取access_token
     * @param authCode 授权码
     * @return ApiResult
     * @throws IOException IO异常
     */
    public void getAccessToken(String type,String authCode) throws IOException {
        String app_id = "";
        String secret = "";
        String api_end_point = "";
        String api_access_token = "";

        if (type.equals("qianchuan")){
            app_id =  OceanQianChuanEnum.QIANCHUAN_APP_ID;
            secret =  OceanQianChuanEnum.QIANCHUAN_SECRET;
            api_end_point =  OceanQianChuanEnum.API_END_POINT;
            api_access_token =  OceanQianChuanEnum.API_ACCESS_TOKEN;
        }else {
            app_id =  OceanADEnum.AD_APP_ID;
            secret =  OceanADEnum.AD_SECRET;
            api_end_point =  OceanADEnum.API_END_POINT;
            api_access_token =  OceanADEnum.API_ACCESS_TOKEN;
        }

        // 构建请求体
        RequestBody body = RequestBody.create(
                MIME_JSON,
                JSON.toJSONString(Map.of(
                        "app_id", app_id,
                        "secret", secret,
                        "auth_code", authCode
                ))
        );
        Request request = new Request.Builder()
                .url(api_end_point + api_access_token)
                .post(body)  // 直接使用post()方法更简洁
                .header(HttpHeaders.CONTENT_TYPE, MIME_JSON.toString())  // 使用标准MediaType
                .build();
        this.execute(type,request);
    }

    /**
     * 刷新Token
     * @return ApiResult
     * @throws IOException IO异常
     */
    public void refreshToken(String type) throws IOException {
        String app_id = "";
        String secret = "";
        String api_end_point = "";
        String api_refresh_token = "";

        if (type.equals("qianchuan")){
            app_id =  OceanQianChuanEnum.QIANCHUAN_APP_ID;
            secret =  OceanQianChuanEnum.QIANCHUAN_SECRET;
            api_end_point =  OceanQianChuanEnum.API_END_POINT;
            api_refresh_token =  OceanQianChuanEnum.API_REFRESH_TOKEN;
        }else {
            app_id =  OceanADEnum.AD_APP_ID;
            secret =  OceanADEnum.AD_SECRET;
            api_end_point =  OceanADEnum.API_END_POINT;
            api_refresh_token =  OceanADEnum.API_REFRESH_TOKEN;
        }

        List<TokenEntity> tokenEntityList = list().stream().filter(token-> token.getTokenType().equals(type)).collect(Collectors.toList());
        // 构建请求体（使用你的Map结构，但采用更规范的MediaType）
        RequestBody body = RequestBody.create(
                MIME_JSON,
                JSON.toJSONString(Map.of(
                        "app_id", app_id,
                        "secret", secret,
                        "refresh_token", tokenEntityList.get(0).getRefreshToken()
                ))
        );
        Request request = new Request.Builder()
                .url(api_end_point + api_refresh_token)
                .post(body)  // 直接使用post()方法更简洁
                .header(HttpHeaders.CONTENT_TYPE, MIME_JSON.toString())  // 使用标准MediaType
                .build();

        this.execute(type,request);
    }

    /**
     * 执行请求
     * @param request 请求
     * @return JSONObject
     * @throws IOException IO异常
     */
    protected void execute(String type, Request request) throws IOException {

        OkHttpClient client = new OkHttpClient().newBuilder().build();
        Response response = client.newCall(request).execute();

        if (response.body() == null) {
            throw new RuntimeException("【" + type + "】巨量接口返回空响应");
        }

        // ⚠ response.body().string() 只能读取一次
        String respStr = response.body().string();

        // 👇 打印远程接口真实返回
        System.out.println("======== 【" + type + "】刷新接口原始返回 ========");
        System.out.println(respStr);
        System.out.println("===============================================");

        JSONObject result = JSONObject.parseObject(respStr);

        Integer code = result.getInteger("code");

        if (code == null || code != 0) {
            System.out.println("❌ 【" + type + "】刷新失败，code=" + code);
            System.out.println("完整返回：" + result);
            return;   // 失败直接返回
        }

        JSONObject data = result.getJSONObject("data");

        if (data == null) {
            System.out.println("❌ 【" + type + "】返回 data 为空");
            return;
        }

        String accessToken = data.getString("access_token");
        int accessExpires = data.getIntValue("expires_in");

        String refreshToken = data.getString("refresh_token");
        int refreshExpires = data.getIntValue("refresh_token_expires_in");

        TokenEntity tokenEntity = new TokenEntity();
        tokenEntity.setTokenType(type);
        tokenEntity.setAccessToken(accessToken);
        tokenEntity.setRefreshToken(refreshToken);
        tokenEntity.setAccessTokenExpires(LocalDateTime.now().plusSeconds(accessExpires));
        tokenEntity.setRefreshTokenExpires(LocalDateTime.now().plusSeconds(refreshExpires));

        List<TokenEntity> tokenEntityList = list().stream()
                .filter(token -> token.getTokenType().equals(type))
                .toList();

        if (!tokenEntityList.isEmpty()) {
            TokenEntity oldToken = tokenEntityList.get(0);
            tokenEntity.setId(oldToken.getId());
            tokenEntity.setAgentId(oldToken.getAgentId());
            tokenEntity.setStatus(oldToken.getStatus());
            update(tokenEntity);
            System.out.println("✅ 【" + type + "】数据库已更新");
        } else {
            add(tokenEntity);
            System.out.println("✅ 【" + type + "】数据库已新增");
        }
    }


    /**
     * 小红书获取Cookie
     * @return
     */
    @Transactional
    public void xhsGetCookie() throws Exception {
        // 1️⃣ 获取 Cookie Header
        String cookieHeader = XhsLoginUtil.getValidCookieHeader();

        // ========== 新增：提取 ads-partner-sid ==========
        String sid = null;
        if (cookieHeader.contains("ads-partner-sid=")) {
            sid = cookieHeader.replaceAll(".*ads-partner-sid=([^;]+).*", "$1");
        }
        if (sid != null) {
            TokenEntity sidToken = new TokenEntity();
            sidToken.setTokenType("ads-partner-sid");
            sidToken.setAccessToken(sid);
            sidToken.setAccessTokenExpires(LocalDateTime.now().plusHours(6));
            sidToken.setCreateTime(now());
            sidToken.setUpdateTime(now());

            List<TokenEntity> sidExists = list().stream()
                    .filter(t -> "ads-partner-sid".equals(t.getTokenType()))
                    .toList();

            if (!sidExists.isEmpty()) {
                sidToken.setId(sidExists.get(0).getId());
                update(sidToken);
            } else {
                add(sidToken);
            }

            System.out.println("✅ ads-partner-sid 已保存：" + sid);
        } else {
            System.out.println("⚠ 未在 cookie 中找到 ads-partner-sid");
        }
        // ========== 新增 END ==========


        // ========== 以下是你原来的逻辑，不动 ==========
        String accessToken = null;
        if (cookieHeader != null && cookieHeader.contains("access-token-partner.xiaohongshu.com=")) {
            accessToken = cookieHeader.replaceAll(
                    ".*access-token-partner\\.xiaohongshu\\.com=([^;]+).*", "$1"
            );
        }

        if (accessToken == null) {
            throw new RuntimeException("未从 Cookie 中提取到 access-token");
        }

        TokenEntity token = new TokenEntity();
        token.setTokenType("xhs-access-token-partner");
        token.setAccessToken(accessToken);
        token.setAccessTokenExpires(LocalDateTime.now().plusHours(6));
        token.setCreateTime(now());
        token.setUpdateTime(now());

        List<TokenEntity> cookieEntityList = list().stream()
                .filter(cookie -> cookie.getTokenType().equals("xhs-access-token-partner"))
                .collect(Collectors.toList());

        if (!cookieEntityList.isEmpty()) {
            TokenEntity oldToken = cookieEntityList.get(0);
            token.setId(oldToken.getId());
            update(token);
        } else {
            add(token);
        }

        System.out.println("✅ 小红书 access-token 已保存到数据库：" + accessToken);
    }

    /**
     * 小红书蒲公英获取Cookie
     * @return
     */
    @Transactional
    public void xhsPgyGetCookie() throws Exception {
        // 1️⃣ 获取 Cookie Header
        String cookieHeader = XhsPgyLoginUtil.getValidCookieHeader();

        // 2️⃣ 提取 access-token
        String accessToken = null;
        if (cookieHeader != null && cookieHeader.contains("access-token-pgy.xiaohongshu.com=")) {
            accessToken = cookieHeader.replaceAll(
                    ".*access-token-pgy\\.xiaohongshu\\.com=([^;]+).*", "$1"
            );
        }

        if (accessToken == null) {
            throw new RuntimeException("未从 Cookie 中提取到 access-token");
        }

        // 3️⃣ 创建实体
        TokenEntity token = new TokenEntity();
        token.setTokenType("xhs-access-token-pgy");
        token.setAccessToken(accessToken);
        token.setAccessTokenExpires(LocalDateTime.now().plusHours(6)); // 估计6小时有效
        token.setCreateTime(now());
        token.setUpdateTime(now());

        // 4️⃣ 存入数据库（根据你的 Mapper 实现方式）

        List<TokenEntity> cookieEntityList = list().stream().filter(cookie-> cookie.getTokenType().equals("xhs-access-token-pgy")).collect(Collectors.toList());
        if (!cookieEntityList.isEmpty()) {
            TokenEntity oldToken = cookieEntityList.get(0);
            token.setId(oldToken.getId());
            update(token);
        }else {
            add(token);
        }

        System.out.println("✅ 小红书-蒲公英 access-token 已保存到数据库：" + accessToken);
    }



    /**
     * 小红书乘风平台获取Cookie
     */

    @Transactional
    public void xhsGetChengfengToken() throws Exception {

        // 1) 从 Playwright 工具类获取 token
        String cfToken = XhsLoginUtil.getChengfengToken();

        if (cfToken == null || cfToken.isEmpty()) {
            throw new RuntimeException("未成功获取乘风平台 access-token");
        }

        // 2) 构建 TokenEntity
        TokenEntity token = new TokenEntity();
        token.setTokenType("xhs-access-token-chengfeng");
        token.setAccessToken(cfToken);
        token.setAccessTokenExpires(LocalDateTime.now().plusHours(6));
        token.setCreateTime(now());
        token.setUpdateTime(now());

        // 3) 存库（更新或新增）
        List<TokenEntity> old = this.list().stream()
                .filter(t -> t.getTokenType().equals("xhs-access-token-chengfeng"))
                .toList();

        if (!old.isEmpty()) {
            token.setId(old.get(0).getId());
            this.update(token);
        } else {
            this.add(token);
        }

        System.out.println("✅ 乘风平台 token 已保存：" + cfToken);
    }


    @Override
    public void xhsOauthGetToken(String authCode) throws IOException {
        // 1️⃣ 构造请求体
        Map<String, Object> bodyMap = new HashMap<>();
        bodyMap.put("app_id", XhsEnum.XHS_APP_ID);
        bodyMap.put("secret", XhsEnum.XHS_SECRET);
        bodyMap.put("auth_code", authCode);

        RequestBody body = RequestBody.create(
                MIME_JSON,
                JSON.toJSONString(bodyMap)
        );

        // 2️⃣ 构造 HTTP 请求
        Request request = new Request.Builder()
                .url(XhsEnum.API_ACCESS_TOKEN_URL)
                .post(body)
                .header(HttpHeaders.CONTENT_TYPE, MIME_JSON_STRING)
                .build();

        // 3️⃣ 执行并保存到数据库
        executeXhsOauth(request);
    }


    @Override
    public void xhsOauthRefreshToken() throws IOException {
        // 1️⃣ 先从数据库拿旧的 refresh_token
        TokenEntity old = this.list().stream()
                .filter(t -> "xhs-token".equals(t.getTokenType()))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("未找到小红书 OAuth token 记录，请先调用 xhsOauthGetToken 完成首轮授权"));

        // 2️⃣ 构造请求体
        Map<String, Object> bodyMap = new HashMap<>();
        bodyMap.put("app_id", XhsEnum.XHS_APP_ID);
        bodyMap.put("secret", XhsEnum.XHS_SECRET);
        bodyMap.put("refresh_token", old.getRefreshToken());

        RequestBody body = RequestBody.create(
                MIME_JSON,
                JSON.toJSONString(bodyMap)
        );

        // 3️⃣ 构造 HTTP 请求
        Request request = new Request.Builder()
                .url(XhsEnum.API_REFRESH_TOKEN_URL)
                .post(body)
                .header(HttpHeaders.CONTENT_TYPE, MIME_JSON_STRING)
                .build();

        // 4️⃣ 执行并保存新 token
        executeXhsOauth(request);
    }

    /**
     * 小红书 OAuth2 通用执行方法：
     *  - 解析响应
     *  - 判断 success / code
     *  - 写入 token 表，tokenType = xhs-token
     */
    private void executeXhsOauth(Request request) throws IOException {
        OkHttpClient client = new OkHttpClient().newBuilder().build();
        Response response = client.newCall(request).execute();

        if (response.body() == null) {
            throw new RuntimeException("小红书 OAuth 接口返回空响应");
        }

        String respStr = response.body().string();
        System.out.println("🧾 [XHS-TOKEN] 接口返回：" + respStr);

        JSONObject result = JSONObject.parseObject(respStr);

        Integer code = result.getInteger("code");
        Boolean success = result.getBoolean("success");
        String msg = result.getString("msg");

        if (code == null || code != 0 || (success != null && !success)) {
            throw new RuntimeException("小红书 OAuth 调用失败：code=" + code + ", msg=" + msg);
        }

        JSONObject data = result.getJSONObject("data");
        if (data == null) {
            throw new RuntimeException("小红书 OAuth 返回 data 为空");
        }

        String accessToken = data.getString("access_token");
        Long accessExpiresIn = data.getLong("access_token_expires_in");

        String refreshToken = data.getString("refresh_token");
        Long refreshExpiresIn = data.getLong("refresh_token_expires_in");

        // 🔐 基础校验
        if (accessToken == null || refreshToken == null) {
            throw new RuntimeException("小红书 OAuth 返回的 token 为空，请检查响应内容");
        }

        // 组装 TokenEntity
        TokenEntity token = new TokenEntity();
        token.setTokenType("xhs-token");
        token.setAccessToken(accessToken);
        token.setRefreshToken(refreshToken);

        if (accessExpiresIn != null) {
            token.setAccessTokenExpires(LocalDateTime.now().plusSeconds(accessExpiresIn));
        }
        if (refreshExpiresIn != null) {
            token.setRefreshTokenExpires(LocalDateTime.now().plusSeconds(refreshExpiresIn));
        }

        token.setCreateTime(now());
        token.setUpdateTime(now());

        // 查询是否已有记录
        List<TokenEntity> list = this.list().stream()
                .filter(t -> "xhs-token".equals(t.getTokenType()))
                .collect(Collectors.toList());

        if (!list.isEmpty()) {
            // 更新
            TokenEntity old = list.get(0);
            token.setId(old.getId());
            this.update(token);
            System.out.println("✅ [XHS-TOKEN] 已更新 token 记录，access_token=" + accessToken);
        } else {
            // 新增
            this.add(token);
            System.out.println("✅ [XHS-TOKEN] 已新增 token 记录，access_token=" + accessToken);
        }
    }




}
