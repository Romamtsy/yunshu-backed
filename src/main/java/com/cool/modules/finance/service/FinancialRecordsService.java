package com.cool.modules.finance.service;

import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseService;
import com.cool.modules.finance.entity.FinancialRecordsEntity;
import com.cool.modules.finance.service.impl.FinancialRecordsServiceImpl;
import com.cool.modules.tiktok.entity.AdLocalMoneyEntity;

import java.util.List;

/**
 * 财务-财务记录
 */
public interface FinancialRecordsService extends BaseService<FinancialRecordsEntity> {


    public FinancialRecordsEntity createByVl(JSONObject requestParams);

    public FinancialRecordsServiceImpl.ExcelImportResult createByExcel(List<FinancialRecordsEntity> list);

    public FinancialRecordsServiceImpl.ExcelImportResult createByBatch(List<FinancialRecordsEntity> list);


}
