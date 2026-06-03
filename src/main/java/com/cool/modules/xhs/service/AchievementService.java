package com.cool.modules.xhs.service;

import com.cool.core.base.BaseService;
import com.cool.modules.xhs.entity.AchievementEntity;

import java.util.*;
import java.math.BigDecimal;


/**
 * 小红书-拿点
 */
public interface AchievementService extends BaseService<AchievementEntity> {

    /**
     * 初始化某个双月的策略模板
     */
    void initCycle(String cycle);

    /**
     * 根据策略+基础数据计算实际达成金额/比例
     */
    void calculate(String cycle);

    /**
     * 获取所有存在的双月 cycle（去重）
     */
    List<String> getDistinctCycles();


    /**
     * 新增双月（创建模板 + 设置业绩目标）
     */
    void addCycle(String cycle, BigDecimal targetAmount);

    /**
     * 编辑双月业绩目标（更新所有行 targetAmount）
     */
    void editCycle(String cycle, BigDecimal targetAmount);


}
