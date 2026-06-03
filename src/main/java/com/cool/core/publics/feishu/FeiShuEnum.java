package com.cool.core.publics.feishu;

import com.lark.oapi.Client;

public class FeiShuEnum {

    public static final String APP_ID = "cli_a8d13036657c5013"; // 应用版本

    public static final String APP_SECRET = "XFpqyqMEALroCN6dZQpFGgsmaIrZsW6J"; // 应用唯一标识符

    public static final Client CLIENT = Client.newBuilder(APP_ID, APP_SECRET).build(); // 请求头生成

    public static final String DOMAIN = "https://open.feishu.cn"; // 飞书域名

    public static final String APP_ACCESS_TOKEN = "/open-apis/auth/v3/app_access_token/internal"; // 获取飞书token



}