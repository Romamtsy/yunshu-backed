package com.cool.modules.x2.service;

import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseService;
import com.cool.modules.x2.entity.UnbindNoteDetailEntity;
import com.cool.modules.x2.vo.UnbindNotePageVo;
import com.mybatisflex.core.paginate.Page;

/**
 * 小红书x2-解绑笔记监控详情
 */
public interface UnbindNoteDetailService extends BaseService<UnbindNoteDetailEntity> {

    /**
     * 小红书x2-获取解绑笔记监控详情
     * @return T/F
     */
    void getUnbindNoteDetailList() throws Exception;

    Page<UnbindNotePageVo> unbindNotePage(JSONObject params, Page<UnbindNotePageVo> page);

    void updateFieldByNoteId(UnbindNoteDetailEntity dto);
}
