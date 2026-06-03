package com.cool.modules.tiktok.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.modules.tiktok.entity.PredictionSpillEntity;
import com.cool.modules.tiktok.service.PredictionSpillService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.RequestMapping;

@Tag(name = "抖音-吐点预测", description = "抖音-吐点预测")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminPredictionSpillController extends BaseController<PredictionSpillService, PredictionSpillEntity> {

    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {}

}
