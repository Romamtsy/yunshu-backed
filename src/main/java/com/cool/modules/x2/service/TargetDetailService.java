package com.cool.modules.x2.service;

import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseService;
import com.cool.core.request.R;
import com.cool.modules.x2.entity.TargetDetailEntity;
import com.cool.modules.x2.vo.*;
import com.mybatisflex.core.paginate.Page;
import org.springframework.transaction.annotation.Transactional;

/**
 * 小红书x2-品牌公司数据
 */
public interface TargetDetailService extends BaseService<TargetDetailEntity> {

    /**
     * 小红书x2-获取品牌公司数据
     * @return T/F
     */
    void getTargetDetailList() throws Exception;

    /**
     * 小红书x2-计算X2基础推算数据
     * @return T/F
     */
    void countX2Base() throws Exception;


    void syncPolicyLastUseDate() throws Exception;

    /**
     * 小红书x2-有效客户数监测多维表
     * @return List<AccountMonitorEntity></>
     */
    Page TargetEffectiveCompanyPage(JSONObject requestParams, Page<TargetEffectiveCompanyPageVo> page);

    Page<TargetJjAmountPageVo> TargetJjAmountPage(JSONObject params, Page<TargetJjAmountPageVo> page);

    Page<EffectiveRetentionVo> retentionPage(JSONObject params, Page<EffectiveRetentionVo> page);

    Page<TargetLiveCostPageVo> liveCostPage(JSONObject params, Page<TargetLiveCostPageVo> page);

}
