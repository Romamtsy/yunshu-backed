package com.cool.modules.x2.controller.admin;

import cn.hutool.json.JSONObject;
import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseController;
import com.cool.core.enums.Apis;
import com.cool.core.request.PageResult;
import com.cool.core.request.R;
import com.cool.modules.x2.entity.SPUDetailEntity;
import com.cool.modules.x2.entity.UnbindNoteDetailEntity;
import com.cool.modules.x2.service.UnbindNoteDetailService;
import com.cool.modules.x2.vo.UnbindNotePageVo;
import com.mybatisflex.core.paginate.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 小红书x2-解绑笔记监控详情
 */
@Tag(name = "小红书x2-解绑笔记监控详情", description = "小红书x2-解绑笔记监控详情")
@CoolRestController(api = {Apis.ADD, Apis.DELETE, Apis.UPDATE, Apis.PAGE, Apis.LIST, Apis.INFO})
public class AdminUnbindNoteDetailController extends BaseController<UnbindNoteDetailService, UnbindNoteDetailEntity> {
    @Override
    protected void init(HttpServletRequest request, JSONObject requestParams) {

    }

    @PostMapping("/getUnbindNoteDetailList")
    @Operation(summary = "小红书x2-获取解绑笔记监控详情", description = "小红书x2-获取解绑笔记监控详情")
    @TokenIgnore
    public R getUnbindNoteDetailList() throws Exception {
        service.getUnbindNoteDetailList();
        return R.ok();
    }


    @PostMapping("/unbindNotePage")
    @Operation(summary = "解绑笔记 - 多维聚合分页")
    public R<PageResult<UnbindNotePageVo>> page(@RequestBody JSONObject params) {
        Page<UnbindNotePageVo> page = new Page<>(params.getInt("page", 1), params.getInt("size", 20));

        Page pageResult = service.unbindNotePage(params, page);
        return R.ok(pageResult(pageResult));
    }


    @PostMapping("/updateFieldByNoteId")
    public R updateFieldByNoteId(@RequestBody UnbindNoteDetailEntity dto) {

        service.updateFieldByNoteId(dto);
        return R.ok();
    }
}