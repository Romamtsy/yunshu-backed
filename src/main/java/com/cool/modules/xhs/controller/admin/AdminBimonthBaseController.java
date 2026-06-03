package com.cool.modules.xhs.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R;
import com.cool.modules.xhs.entity.BimonthBaseEntity;
import com.cool.modules.xhs.service.BimonthBaseService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import com.cool.core.annotation.TokenIgnore;

/**
 * 小红书-双月基础明细基表
 */
@Tag(name = "小红书-双月基础明细基表", description = "小红书-双月基础明细基表")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminBimonthBaseController extends BaseController<BimonthBaseService, BimonthBaseEntity> {

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
        // 暂时无查询条件
    }

    /**
     * 全量生成所有双月基础明细
     */
    @PostMapping("/generateAll")
    @TokenIgnore
    public R generateAll() {
        service.generateAllBase();
        return R.ok("已全量生成所有双月基础明细");
    }
}
