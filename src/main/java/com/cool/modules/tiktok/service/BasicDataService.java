package com.cool.modules.tiktok.service;

import com.cool.core.base.BaseService;
import com.cool.modules.tiktok.entity.BasicDataEntity;
import java.util.Map;
import java.util.List;

public interface BasicDataService extends BaseService<BasicDataEntity> {

    void buildBaseData();

    void updateDailyBaseData();

    /** 返回上下两层（好玩/趣为）2026全量数据，外层 Map 的 Key 为公司名 */
    Map<String, List<Map<String, Object>>> getPlatformMoney();

    Map<String, Object> getWeeklyStats(String companyBelong);

    Map<String, Object> getWeeklyTrend(String companyBelong);

    Map<String, Object> getMonthlyFocus(String companyBelong);

    List<Map<String, Object>> getIncentiveStats(String companyBelong);

    Map<String, Object> getDateRange();

    Map<String, Object> getSummary(Map<String, Object> params);
}