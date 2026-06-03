package com.cool.modules.account.service;


import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseService;
import com.cool.core.request.R;
import com.cool.modules.account.entity.AccountMonitorEntity;
import com.cool.modules.account.vo.AccountMonitorMonthOperationRatioLowVo;
import com.cool.modules.account.vo.AccountMonitorMonthUnqualifiedVo;
import com.cool.modules.account.vo.AccountMonitorMonthVo;
import com.cool.modules.account.vo.AccountMonitorTagCompareVo;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;
import com.mybatisflex.core.row.Row;

import java.time.LocalDate;

/**
 * 客户监控
 */
public interface AccountMonitorService extends BaseService<AccountMonitorEntity> {

    /**
     * 更新账户日均数据
     * @return T/F
     */
    R saveAccountDay() throws Exception;

    /**
     * 更新账户日均数据 - 时间跨度
     * @return T/F
     */
    R saveAccountDayTime() throws Exception;

    /**
     * 客户监测(月表)-分页
     * @return List<AccountMonitorEntity></>
     */
    Page monthPage(JSONObject requestParams, Page<AccountMonitorMonthVo> page);


    /**
     * 客户监测-不合格使用率-分页
     * @return List<AccountMonitorMonthUnqualifiedVo></>
     */
    Page monthUnqualifiedPage(JSONObject requestParams, Page<AccountMonitorMonthUnqualifiedVo> page);

    /**
     * 客户监测-不合格使用率-分页
     * @return List<AccountMonitorMonthOperationRatioLowVo></>
     */
    Page monthOperationRatioLowPage(JSONObject requestParams, Page<AccountMonitorMonthOperationRatioLowVo> page);

    /**
     * 客户账户-标签偏差(上月)-分页
     * @return List<AccountMonitorTagCompareVo></>
     */
    Page monthOperationTagComparePage(JSONObject requestParams, Page<AccountMonitorTagCompareVo> page);

    /**
     * 客户账户-标签统计
     * @return JSONObject</>
     */
    com.alibaba.fastjson2.JSONObject monthUseStat(JSONObject requestParams);

    /**
     * 客户账户-使用率监控推送
     * @return JSONObject</>
     */
    void pushUseRateForFeiShu() throws Exception;

    /**
     * 客户账户-同步竞价消耗
     * @return JSONObject</>
     */
    void syncBiddingCost() throws Exception;

    void syncBiddingCost(LocalDate startDate, LocalDate endDate) throws Exception;

}
