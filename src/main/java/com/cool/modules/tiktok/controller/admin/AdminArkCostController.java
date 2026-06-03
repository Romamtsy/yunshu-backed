package com.cool.modules.tiktok.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.tiktok.entity.ArkCostEntity;
import com.cool.modules.tiktok.service.ArkCostService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;

// 🔴 关键点：导入 R 对象
import com.cool.core.request.R;

/**
 * 巨量方舟消耗明细数据
 */
@Tag(name = "巨量方舟消耗明细数据", description = "巨量方舟消耗明细数据")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminArkCostController extends BaseController<ArkCostService, ArkCostEntity> {

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
    }

    @Operation(summary = "手动触发：一键抓取并同步最新消耗数据")
    @PostMapping("/triggerSync")
    @TokenIgnore
    public R triggerSync() {  // 🔴 返回类型由 Object 改为 R
        try {
            service.syncArkCostData();
            // 🔴 使用 R.ok()
            return R.ok("数据抓取与入库流程执行成功！请刷新列表查看。");
        } catch (Exception e) {
            e.printStackTrace();
            return R.error("同步失败：" + e.getMessage());
        }
    }
}