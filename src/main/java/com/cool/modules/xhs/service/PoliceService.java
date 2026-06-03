package com.cool.modules.xhs.service;

import com.cool.core.base.BaseService;
import com.cool.modules.xhs.entity.PoliceEntity;
import com.mybatisflex.core.paginate.Page;
import com.alibaba.fastjson2.JSONObject;
import java.util.List;


/**
 * 小红书-政策管理
 */
public interface PoliceService extends BaseService<PoliceEntity> {

    /**
     * 分页查询（带搜索条件）
     */
    Page<PoliceEntity> page(JSONObject params, Page<PoliceEntity> page);

    /**
     * 从 Excel 数据初始化政策
     */
    void initPolicyFromExcel(List<JSONObject> excelList);



    /**
     * ==========================================
     * 自动顺延全部政策（无条件）
     * 月返点：自然月自动补下一月
     * 双月返点：自然双月自动补下一双月
     * ==========================================
     */
    void autoExtendPolicy();

    /**
     * 同步主体开户时间
     */
    void syncOpenDate();


    /**
     * 根据客户简称，同步政策表中的打款方
     * customer_short_name -> fin_pay_group.group_name -> pay_company
     */
    void syncPayCompanyByCustomerShortName();



}
