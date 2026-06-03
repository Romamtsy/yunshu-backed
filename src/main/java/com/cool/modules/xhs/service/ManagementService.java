package com.cool.modules.xhs.service;

import com.cool.core.base.BaseService;
import com.cool.modules.xhs.entity.ManagementEntity;

/**
 * 小红书-用户管理表
 */
public interface ManagementService extends BaseService<ManagementEntity> {

    /** 同步用户管理 */
    void syncUserManagement();

    void updateWeekStatus(String userId, String weekKey, Integer weekValue);

}
