package com.cool.modules.policy.service;

import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseService;
import com.cool.modules.policy.entity.PolQuWeiEntity;
import com.cool.modules.policy.vo.PolicyVo;
import com.mybatisflex.core.paginate.Page;

import java.util.List;

/**
 * 政策管理_趣为
 */
public interface PolQuWeiService extends BaseService<PolQuWeiEntity> {

    /**
     * 新增广告主及其政策 (统一入口)
     */
    void addAdvertiser(JSONObject requestParams);

    /**
     * 客户政策管理-分页
     */
    Page policyPage(JSONObject requestParams, Page<PolicyVo> page);

    /**
     * 客户政策管理-列表
     */
    List<PolicyVo> policyList(JSONObject requestParams);

    /**
     * 从基础返点表主表补全导入数据
     */
    void policyDataInitialization();

    /**
     * 长期政策自动创建
     */
    void policyLongTimeCreate();
}