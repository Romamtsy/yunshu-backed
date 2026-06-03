package com.cool.modules.policy.service;

import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseService;
import com.cool.modules.account.vo.AccountMonitorMonthVo;
import com.cool.modules.policy.entity.PolicyEntity;
import com.cool.modules.policy.vo.PolicyVo;
import com.mybatisflex.core.paginate.Page;

import java.util.List;

/**
 * 返点政策
 */
public interface PolicyService extends BaseService<PolicyEntity> {

    /**
     * 政策数据初始化
     * @return JSONObject</>
     */
    void policyDataInitialization() throws Exception;

    /**
     * 客户政策管理-分页
     * @return List<AccountMonitorEntity></>
     */
    Page policyPage(JSONObject requestParams, Page<PolicyVo> page);

    List<PolicyVo> policyList(JSONObject requestParams);

    List<PolicyVo> getAdvertiser();

    /**
     * 长期政策自动创建
     * @return
     */
    void policyLongTimeCreate();
}
