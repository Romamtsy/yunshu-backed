package com.cool.modules.xhs.service;

import com.cool.core.base.BaseService;
import com.cool.modules.xhs.entity.UserEntity;

/**
 * 小红书-客户信息表
 */
public interface UserService extends BaseService<UserEntity> {
    /**
     * 同步小红书子账户
     * @return 同步条数
     */
    int syncSubAccounts();

    /**
     * 根据 virtualSellerId 计算双月消耗并更新到 User 表
     */
    void calcBiMonthConsumeBySellerId(String virtualSellerId);


}
