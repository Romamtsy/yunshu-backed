package com.cool.modules.xhs.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.xhs.entity.TwoNameEntity;
import com.cool.modules.xhs.service.TwoNameService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 小红书-二代名称表
 */
@Tag(name = "小红书-二代名称表", description = "小红书-二代名称表")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminTwoNameController extends BaseController<TwoNameService, TwoNameEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

        var qw = com.mybatisflex.core.query.QueryWrapper.create();

        // ===============================
        // 模糊匹配
        // ===============================
        String userName = requestParams.getStr("userName");
        if (userName != null && !userName.isEmpty()) {
            qw.like("user_name", userName);
        }

        String twoName = requestParams.getStr("twoName");
        if (twoName != null && !twoName.isEmpty()) {
            qw.like("two_name", twoName);
        }

        // 🌟 新增：二代全称模糊匹配
        String twoFullName = requestParams.getStr("twoFullName");
        if (twoFullName != null && !twoFullName.isEmpty()) {
            qw.like("two_full_name", twoFullName);
        }

        // ===============================
        // 二代名称状态筛选
        // ===============================
        String twoNameStatus = requestParams.getStr("twoNameStatus");

        if ("EMPTY".equals(twoNameStatus)) {
            // 二代名称为空（NULL 或 ''）
            qw.and("(two_name IS NULL OR two_name = '')");
        }

        if ("HAS".equals(twoNameStatus)) {
            // 二代名称不为空
            qw.and("(two_name IS NOT NULL AND two_name <> '')");
        }

        // ===============================
        // 默认排序
        // ===============================
        qw.orderBy("update_time", false);

        // ===============================
        // 只调用一次
        // ===============================
        setPageOption(createOp().queryWrapper(qw));
    }

}