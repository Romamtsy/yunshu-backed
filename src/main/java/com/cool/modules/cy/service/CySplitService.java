package com.cool.modules.cy.service;

import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseService;
import com.cool.core.request.R;
import com.cool.modules.cy.entity.CySplitEntity;

/**
 * 策源管理-文案拆解
 */
public interface CySplitService extends BaseService<CySplitEntity> {

    /**
     * 文案组合/润色
     * @return
     */
    R splitOrMimic(JSONObject requestParams) throws Exception;
}
