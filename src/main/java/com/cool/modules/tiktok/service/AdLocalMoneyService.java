package com.cool.modules.tiktok.service;

import com.cool.core.base.BaseService;
import com.cool.modules.tiktok.entity.AdLocalMoneyEntity;

import java.util.List;
import java.util.Map;
/**
 * 抖音-AD本地推真实拿点数据
 */
public interface AdLocalMoneyService extends BaseService<AdLocalMoneyEntity> {

    /**
     * 批量导入 AD 本地推数据（前端已将 Excel 解析为 JSON）
     *
     * @param list 前端传入的数据列表，每一项对应一行记录
     * @return 导入结果统计信息：
     *         total    - 接收的总条数
     *         inserted - 新增条数
     *         updated  - 更新条数
     *         skipped  - 无需更新的条数
     *         message  - 汇总描述，可直接返回给前端展示
     */
    Map<String, Object> importData(List<AdLocalMoneyEntity> list);


}
