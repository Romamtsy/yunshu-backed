package com.cool.modules.tiktok.service;

import com.cool.core.base.BaseService;
import com.cool.modules.tiktok.entity.qcMoneyEntity;

import java.util.List;
import java.util.Map;

/**
 * 千川真实拿点数据1
 */
public interface qcMoneyService extends BaseService<qcMoneyEntity> {


    /**
     * Excel 导入业务逻辑（返回导入统计结果）
     *
     * @param list Excel 解析后的数据列表
     * @return 包含新增、更新、跳过数量的统计结果
     */
    Map<String, Object> importExcelData(List<Map<String, Object>> list);






}
