package com.cool.modules.cy.service;

import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseService;
import com.cool.core.request.R;
import com.cool.modules.cy.entity.CyBaseEntity;

import java.util.List;

/**
 * 策源管理-文案基础
 */
public interface CyBaseService extends BaseService<CyBaseEntity> {

    /**
     * 文案基础-链接转文案
     * @return T/F
     */
    R shareToContent(JSONObject requestParams) throws Exception;

    /**
     * 获取关键字数组
     * @return List<String>
     */
    List<String> getKeywordGroupList() throws Exception;
}
