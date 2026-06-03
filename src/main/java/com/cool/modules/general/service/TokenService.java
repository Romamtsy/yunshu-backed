package com.cool.modules.general.service;

import com.cool.core.base.BaseService;
import com.cool.modules.general.entity.TokenEntity;

import java.io.IOException;

/**
 * token模块
 */
public interface TokenService extends BaseService<TokenEntity> {

    /**
     * 获取access_token
     * @param authCode 授权码
     * @return
     * @throws IOException IO异常
     */
     void getAccessToken(String type,String authCode) throws IOException;

    /**
     * 刷新Token
     * @return
     * @throws IOException IO异常
     */
     void refreshToken(String type) throws IOException;

    /**
     * 小红书获取cookie
     * @return
     */
    void xhsGetCookie() throws Exception;

    /**
     * 小红书获取cookie
     * @return
     */
    void xhsPgyGetCookie() throws Exception;

    /**
     * 小红书 - 获取乘风平台 token
     */
    void xhsGetChengfengToken() throws Exception;

    /**
     * 小红书 OAuth2 - 使用 auth_code 获取 access_token + refresh_token
     */
    void xhsOauthGetToken(String authCode) throws IOException;

    /**
     * 小红书 OAuth2 - 使用 refresh_token 刷新 access_token
     */
    void xhsOauthRefreshToken() throws IOException;




}
