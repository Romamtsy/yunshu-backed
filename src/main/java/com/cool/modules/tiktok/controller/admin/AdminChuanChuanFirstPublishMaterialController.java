package com.cool.modules.tiktok.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R;
import com.cool.modules.tiktok.entity.ChuanChuanFirstPublishMaterialEntity;
import com.cool.modules.tiktok.service.ChuanChuanFirstPublishMaterialService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * 千川首发素材指标表
 */
@Tag(name = "千川首发素材指标表", description = "千川首发素材指标表")
@CoolRestController(cname = "chuanChuanFirstPublishMaterial", api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminChuanChuanFirstPublishMaterialController extends BaseController<ChuanChuanFirstPublishMaterialService, ChuanChuanFirstPublishMaterialEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

    }

    @Operation(summary = "手动触发：抓取并同步千川首发素材指标")
    @PostMapping("/triggerSync")
    @TokenIgnore
    public R triggerSync(@org.springframework.web.bind.annotation.RequestParam(value = "period", required = false) String period) {
        try {
            service.syncData(period);
            return R.ok("数据抓取与入库流程执行成功！");
        } catch (Exception e) {
            e.printStackTrace();
            return R.error("同步失败：" + e.getMessage());
        }
    }
}
