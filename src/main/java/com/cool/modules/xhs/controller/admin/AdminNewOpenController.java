package com.cool.modules.xhs.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.R;
import com.cool.modules.xhs.entity.NewOpenEntity;
import com.cool.modules.xhs.service.NewOpenService;
import com.mybatisflex.core.query.QueryWrapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/**
 * 小红书-双月新开客户名单
 */
@Tag(name = "小红书-双月新开客户名单", description = "小红书-双月新开客户名单")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminNewOpenController
        extends BaseController<NewOpenService, NewOpenEntity> {

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

        QueryWrapper qw = QueryWrapper.create();

        if (requestParams.containsKey("cycle")) {
            qw.eq(NewOpenEntity::getCycle, requestParams.getStr("cycle"));
        }

        setListOption(createOp().queryWrapper(qw));
        setPageOption(createOp().queryWrapper(qw));
    }

    /**
     * Excel 导入
     */
    @PostMapping("/import")
    public R importExcel(@RequestBody List<NewOpenEntity> list) {
        service.importExcel(list);
        return R.ok();
    }
}
