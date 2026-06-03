package com.cool.modules.finance.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R;
import com.cool.modules.finance.dto.SharedWalletDto;
import com.cool.modules.finance.entity.SharedWalletEntity;
import com.cool.modules.finance.service.AgentConsumptionService;
import com.cool.modules.finance.service.SharedWalletService;
import com.mybatisflex.core.paginate.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.util.List;

/**
 * 财务-共享钱包
 */
@Tag(name = "财务-共享钱包", description = "财务-共享钱包")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminSharedWalletController extends BaseController<SharedWalletService, SharedWalletEntity> {
    private AgentConsumptionService agentConsumptionService;

    public AdminSharedWalletController(AgentConsumptionService agentConsumptionService) {
        this.agentConsumptionService  = agentConsumptionService;
    }


    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

    }

    @GetMapping("/getFinBaseData")
    @Operation(summary = "获取 小红书/抖音 充值/代理商消耗数据", description = "获取 小红书/抖音 充值/代理商消耗数据")
    @TokenIgnore
    public R getFinBaseData() {
        // 默认开始日期
        LocalDate start =  LocalDate.of(2025, 12, 1);

        // 默认结束日期（昨天）
        LocalDate end = LocalDate.now().minusDays(1);

        service.syncAllWalletRecords(); // 抖音钱包
        service. importXhsWallet(); // 小红书钱包
        agentConsumptionService.syncAgentConsumption(start,end); // 抖音代理商消耗

        return R.ok();
    }


    @GetMapping("/dySync")
    @Operation(summary = "抖音-获取区间共享钱包/共享钱包转账记录同步", description = "抖音-获取区间共享钱包/共享钱包转账记录同步")
    @TokenIgnore
    public R dySync() {
        service.syncAllWalletRecords();

        return R.ok();
    }


    @GetMapping("/xhsSync")
    @Operation(summary = "小红书-获取区间共享钱包/共享钱包转账记录同步", description = "小红书-获取区间共享钱包/共享钱包转账记录同步")
    @TokenIgnore
    public R xhsSync() {
        return service.importXhsWallet();
    }


    /**
     * 业务台账列表
     */
    @Operation(summary = "共享钱包-业务台账列表")
    @GetMapping("/ledger")
    @TokenIgnore
    public R<List<SharedWalletDto>> ledger(
            @RequestParam String platform,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate
    ) {

        List<SharedWalletDto> list =
                service.listLedger(platform, startDate, endDate);

        return R.ok(list);
    }

    /**
     * 台账 - 垫款明细报表（分页）
     */
    @Operation(summary = " 台账 - 垫款明细报表（分页）")
    @GetMapping("/arrearsDetailReports")
    @TokenIgnore
    public R<Page<SharedWalletDto>> arrearsDetailReports(
            @RequestParam(required = false) String platform,
            @RequestParam(required = false) String port,
            @RequestParam(required = false) String customerName,
            @RequestParam(required = false) String groupName,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            // 分页参数（Cool-Admin / cl-crud 自动传）
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer size
    ) {
        Page<SharedWalletDto> p = new Page<>(page, size);
        return R.ok(
                service.arrearsDetailReports(
                        p,
                        platform,
                        port,
                        customerName,
                        groupName,
                        startDate,
                        endDate
                )
        );
    }

}