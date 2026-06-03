package com.cool.modules.cy.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R;
import com.cool.modules.cy.entity.CyBaseEntity;
import com.cool.modules.cy.service.CyBaseService;
import com.cool.modules.metadata.service.MetadataInfoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

import static com.cool.modules.account.entity.table.AccountMonitorEntityTableDef.ACCOUNT_MONITOR_ENTITY;
import static com.cool.modules.cy.entity.table.CyBaseEntityTableDef.CY_BASE_ENTITY;

/**
 * 策源管理-文案基础
 */
@Tag(name = "策源管理-文案基础", description = "策源管理-文案基础")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminCyBaseController extends BaseController<CyBaseService, CyBaseEntity> {

    private CyBaseService cyBaseService;

    public AdminCyBaseController(CyBaseService cyBaseService) {
        this.cyBaseService  = cyBaseService;
    }
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
        // 初始化逻辑
        setPageOption(createOp()
                .fieldEq(CY_BASE_ENTITY.KEYWORDS));
    }

    @PostMapping("/shareToContent")
    @Operation(summary = "文案基础-链接转文案", description = "文案基础-链接转文案")
    @TokenIgnore
    public R shareToContent(@RequestBody JSONObject requestParams) throws Exception {
        return cyBaseService.shareToContent(requestParams);
    }

    @PostMapping("/getKeywordGroupList")
    @Operation(summary = "文案基础-获取关键字", description = "文案基础-获取关键字")
    @TokenIgnore
    public R getKeywordGroupList() throws Exception {
       List<String> list = cyBaseService.getKeywordGroupList();
        return R.ok(list);
    }

}