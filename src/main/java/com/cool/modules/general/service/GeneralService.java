package com.cool.modules.general.service;

import com.cool.core.base.BaseService;
import com.cool.core.request.R;
import com.cool.modules.general.entity.GeneralEntity;

/**
 * 通用模块
 */
public interface GeneralService extends BaseService<GeneralEntity> {

    /**
     * 飞书更新部门信息
     * @return
     */
    void updateDepartmentFeiShu() throws Exception;

    /**
     * 飞书更新用户信息
     * @return
     */
    void updatePersonFeiShu() throws Exception;

    /**
     * 飞书更新职务信息
     * @return
     */
    void updateJobFeiShu() throws Exception;



}
