package com.cool.modules.xhs.service;

import com.cool.core.base.BaseService;
import com.cool.modules.xhs.entity.TuAmountEntity;

import java.math.BigDecimal;
import java.util.Map;
import cn.hutool.json.JSONObject;
import com.mybatisflex.core.query.QueryWrapper;

/**
 * 小红书-真实吐点
 */
public interface TuAmountService extends BaseService<TuAmountEntity> {



    /**
     * 全量重建吐点结果表
     */
    void settleAll();

    /**
     * 指定子账号全量重建（调试用）
     */
    void settleOne(String virtualSellerId);



    /**
     * ⭐ 汇总（给列表上方小字用）
     * 与 page / list 使用完全一致的筛选条件
     */

    Map<String, BigDecimal> getSummary(JSONObject params);

}
