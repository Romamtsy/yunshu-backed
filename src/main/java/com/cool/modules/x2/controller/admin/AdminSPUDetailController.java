package com.cool.modules.x2.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.PageResult;
import com.cool.core.request.R;
import com.cool.modules.x2.entity.SPUDetailEntity;
import com.cool.modules.x2.service.SPUDetailService;
import com.cool.modules.x2.vo.SPUPlantingSellPageVo;
import com.mybatisflex.core.paginate.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;

import java.util.List;

/**
 * 小红书x2-SPU详情指标
 */
@Tag(name = "小红书x2-SPU详情指标", description = "小红书x2-SPU详情指标")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminSPUDetailController extends BaseController<SPUDetailService, SPUDetailEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

    }

    @PostMapping("/getSPUDetailList")
    @Operation(summary = "小红书x2-获取SPU详情数据", description = "小红书x2-获取SPU详情数据")
    @TokenIgnore
    public R getSPUDetailList() throws Exception {
        service.getSPUDetailList();
        return R.ok();
    }


//    @PostMapping("/countSPUDetailList")
//    @Operation(summary = "小红书x2-计算SPU详情数据", description = "小红书x2-计算SPU详情数据")
//    @TokenIgnore
//    public R countSPUDetailList() throws Exception {
//        service.countSPUDetailList();
//        return R.ok();
//    }


    @PostMapping("/SPUDoubleMeetSpuPage")
    @Operation(summary = "小红书x2-种草-双投spu多维表监测", description = "小红书x2-种草-双投spu多维表监测")
    @TokenIgnore
    public R<PageResult<SPUDetailEntity>> SPUDoubleMeetSpuPage(@RequestAttribute() JSONObject requestParams) {
        // 转换请求参数
        Integer page = requestParams.getInt("page", 1);
        Integer size = requestParams.getInt("size", 20);
        if (requestParams.getBool("isExport")){
            size = 99999;
        }
        Page pageResult = service.SPUDoubleMeetSpuPage(requestParams,new Page<>(page, size));

        return R.ok(pageResult(pageResult));
    }

    @PostMapping("/plantingSellPage")
    @Operation(summary = "电商-种销双投监测多维表")
    public R<PageResult<SPUPlantingSellPageVo>> plantingSellPage(@RequestAttribute() JSONObject requestParams) {

        Integer page = requestParams.getInt("page", 1);
        Integer size = requestParams.getInt("size", 20);
        if (requestParams.getBool("isExport")){
            size = 99999;
        }

        Page data = service.plantingSellPage(requestParams,new Page<>(page, size));

        return R.ok(pageResult(data));
    }


    @PostMapping("/doubleMonthList")
    @Operation(summary = "小红书x2-获取双月列表+本日所属区间", description = "小红书x2-种草-双投spu多维表监测")
    @TokenIgnore
    public R<List<String>> doubleMonthList() {
        return R.ok( service.doubleMonthList());
    }


}