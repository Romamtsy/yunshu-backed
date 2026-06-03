package com.cool.modules.cy.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R;
import com.cool.modules.cy.entity.CySplitEntity;
import com.cool.modules.cy.service.CyBaseService;
import com.cool.modules.cy.service.CySplitService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import static com.cool.modules.cy.entity.table.CyBaseEntityTableDef.CY_BASE_ENTITY;
import static com.cool.modules.cy.entity.table.CySplitEntityTableDef.CY_SPLIT_ENTITY;

/**
 * 策源管理-文案拆解
 */
@Tag(name = "策源管理-文案拆解", description = "策源管理-文案拆解")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminCySplitController extends BaseController<CySplitService, CySplitEntity> {
    private CySplitService cySplitService;

    public AdminCySplitController(CySplitService cySplitService) {
        this.cySplitService  = cySplitService;
    }

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
        // 初始化逻辑
        setPageOption(createOp()
                .fieldEq(CY_SPLIT_ENTITY.KEYWORDS));
    }

    @PostMapping("/splitOrMimic")
    @Operation(summary = "文案拆解/组合/润色", description = "文案拆解/组合/润色")
    @TokenIgnore
    public R splitOrMimic(@RequestBody JSONObject requestParams) throws Exception {
        return cySplitService.splitOrMimic(requestParams);
    }

}