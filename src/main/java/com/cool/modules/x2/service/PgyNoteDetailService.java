package com.cool.modules.x2.service;

import com.cool.core.base.BaseService;
import com.cool.modules.x2.entity.PgyNoteDetailEntity;

/**
 * 小红书x2-蒲公英笔记合作数据
 */
public interface PgyNoteDetailService extends BaseService<PgyNoteDetailEntity> {

    /**
     * 小红书x2- 蒲公英平台 - 获取笔记列表
     * @return T/F
     */
    void getPgyNoteListSync() throws Exception;
}
