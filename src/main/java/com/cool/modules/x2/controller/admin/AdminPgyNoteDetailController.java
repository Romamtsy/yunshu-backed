package com.cool.modules.x2.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R;
import com.cool.modules.x2.entity.PgyNoteDetailEntity;
import com.cool.modules.x2.service.PgyNoteDetailService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * 小红书x2-蒲公英笔记合作数据
 */
@Tag(name = "小红书x2-蒲公英笔记合作数据", description = "小红书x2-蒲公英笔记合作数据")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminPgyNoteDetailController extends BaseController<PgyNoteDetailService, PgyNoteDetailEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

    }

    @PostMapping("/getPgyNoteListSync")
    @Operation(summary = "小红书x2- 蒲公英平台 - 获取笔记列表", description = "小红书x2- 蒲公英平台 - 获取笔记列表")
    @TokenIgnore
    public R getPgyNoteListSync() throws Exception {
        service.getPgyNoteListSync();
        return R.ok();
    }
}