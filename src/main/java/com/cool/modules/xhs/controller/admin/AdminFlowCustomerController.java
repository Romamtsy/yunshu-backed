package com.cool.modules.xhs.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R;
import com.cool.modules.xhs.entity.FlowCustomerEntity;
import com.cool.modules.xhs.service.FlowCustomerService;
import com.mybatisflex.core.query.QueryWrapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import com.cool.core.annotation.TokenIgnore;

import java.util.List;

/**
 * 小红书-双月流转客户名单
 */
@Tag(name = "小红书-双月流转客户名单", description = "小红书-双月流转客户名单")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminFlowCustomerController
        extends BaseController<FlowCustomerService, FlowCustomerEntity> {

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

        QueryWrapper qw = QueryWrapper.create();

        if (requestParams.containsKey("cycle")) {
            qw.eq(FlowCustomerEntity::getCycle, requestParams.getStr("cycle"));
        }

        setListOption(createOp().queryWrapper(qw));
        setPageOption(createOp().queryWrapper(qw));
    }

    /**
     * Excel 导入
     */
    @PostMapping("/import")
    public R importExcel(@RequestBody List<FlowCustomerEntity> list) {
        service.importExcel(list);
        return R.ok();
    }
}
