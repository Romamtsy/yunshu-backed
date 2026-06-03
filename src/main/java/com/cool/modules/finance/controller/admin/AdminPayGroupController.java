package com.cool.modules.finance.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R;
import com.cool.modules.finance.entity.PayGroupEntity;
import com.cool.modules.finance.service.PayGroupService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

import static com.cool.modules.account.entity.table.AccountMonitorEntityTableDef.ACCOUNT_MONITOR_ENTITY;
import static com.cool.modules.finance.entity.table.PayGroupEntityTableDef.PAY_GROUP_ENTITY;

/**
 * 财务-集团打款方映射
 */
@Tag(name = "财务-集团打款方映射", description = "财务-集团打款方映射")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminPayGroupController extends BaseController<PayGroupService, PayGroupEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {
        setPageOption(createOp()
                .fieldEq(PAY_GROUP_ENTITY.PLATFORM)
                .keyWordLikeFields(PAY_GROUP_ENTITY.GROUP_NAME,PAY_GROUP_ENTITY.PAY_COMPANY));
    }


    /**
     * 获取小红书集团列表
     */
    @GetMapping("/xhsGroupList")
    public R<List<String>> xhsGroupList() {
        return R.ok(service.getGroupListByPlatform("小红书"));
    }

    /**
     * 获取抖音集团列表
     */
    @GetMapping("/dyGroupList")
    public R<List<String>> dyGroupList() {
        return R.ok(service.getGroupListByPlatform("抖音"));
    }

}