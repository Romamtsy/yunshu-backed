package com.cool.modules.finance.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R;
import com.cool.modules.finance.entity.AgentConsumptionEntity;
import com.cool.modules.finance.service.AgentConsumptionService;
import com.cool.modules.finance.service.SharedWalletService;
import com.cool.modules.general.service.GeneralService;
import com.cool.modules.general.service.TokenService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

/**
 * 财务-抖音-代理商广告消耗
 */
@Slf4j
@Tag(name = "财务-抖音-代理商广告消耗", description = "财务-抖音-代理商广告消耗")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminAgentConsumptionController extends BaseController<AgentConsumptionService, AgentConsumptionEntity> {

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

    }

    /**
     * ⭐ 手动执行同步任务
     * POST /admin/finance/agent/consumption/sync
     */
    @GetMapping("/sync")
    @Operation(summary = "抖音-同步代理商广告消耗数据", description = "抖音-同步代理商广告消耗数据")
    @TokenIgnore
    public R sync(
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate
    ) {
        try {

            // 默认开始日期
            LocalDate start = (startDate == null || startDate.isBlank())
                    ? LocalDate.of(2025, 12, 1)
                    : LocalDate.parse(startDate);

            // 默认结束日期（昨天）
            LocalDate end = (endDate == null || endDate.isBlank())
                    ? LocalDate.now().minusDays(1)
                    : LocalDate.parse(endDate);

            int added = service.syncAgentConsumption(start, end);

            return R.ok();

        } catch (Exception e) {
            log.error("代理商消耗同步失败: {}", e.getMessage(), e);
            return R.error("同步失败：" + e.getMessage());
        }
    }
}