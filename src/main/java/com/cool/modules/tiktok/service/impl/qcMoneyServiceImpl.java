package com.cool.modules.tiktok.service.impl;

import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.tiktok.entity.qcMoneyEntity;
import com.cool.modules.tiktok.mapper.qcMoneyMapper;
import com.cool.modules.tiktok.service.qcMoneyService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 千川真实拿点数据
 * Excel 导入业务逻辑：
 * - 若客户名称不存在 → 新增
 * - 若存在且数据变更 → 更新
 * - 若数据完全一致 → 跳过
 */
@Service
public class qcMoneyServiceImpl extends BaseServiceImpl<qcMoneyMapper, qcMoneyEntity> implements qcMoneyService {

    @Override
    @TokenIgnore
    public Map<String, Object> importExcelData(List<Map<String, Object>> list) {
        int addCount = 0;
        int updateCount = 0;
        int skipCount = 0;

        for (Map<String, Object> item : list) {
            // 兼容中英文字段名
            Object nameVal = item.getOrDefault("customerName", item.getOrDefault("客户名称", null));
            Object totalVal = item.getOrDefault("totalGet", item.getOrDefault("总拿点", 0));

            if (nameVal == null) {
                skipCount++;
                continue;
            }

            String customerName = nameVal.toString().trim();
            BigDecimal totalGet = new BigDecimal(
                    totalVal == null || totalVal.toString().isEmpty() ? "0" : totalVal.toString()
            );

            // 构建动态激励详情
            Map<String, Object> incentiveDetail = new HashMap<>();
            for (Map.Entry<String, Object> e : item.entrySet()) {
                String key = e.getKey();
                if (!"customerName".equals(key)
                        && !"客户名称".equals(key)
                        && !"totalGet".equals(key)
                        && !"总拿点".equals(key)) {
                    incentiveDetail.put(key, e.getValue());
                }
            }

            // 查询数据库是否已有该客户
            qcMoneyEntity existing = this.queryChain()
                    .eq(qcMoneyEntity::getCustomerName, customerName)
                    .one();

            if (existing == null) {
                // ✅ 不存在 → 新增
                qcMoneyEntity entity = new qcMoneyEntity();
                entity.setCustomerName(customerName);
                entity.setIncentiveDetail(incentiveDetail);
                entity.setTotalGet(totalGet);
                this.save(entity);
                addCount++;
            } else {
                // ✅ 已存在 → 检查是否真的变化
                boolean changed = false;

                // 标准化 JSON 对比（避免类型不一致导致误判）
                Map<String, String> oldNorm = normalizeMap(existing.getIncentiveDetail());
                Map<String, String> newNorm = normalizeMap(incentiveDetail);

                if (!oldNorm.equals(newNorm)) {
                    existing.setIncentiveDetail(incentiveDetail);
                    changed = true;
                }

                if (existing.getTotalGet() == null || existing.getTotalGet().compareTo(totalGet) != 0) {
                    existing.setTotalGet(totalGet);
                    changed = true;
                }

                if (changed) {
                    this.updateById(existing);
                    updateCount++;
                } else {
                    skipCount++;
                }
            }
        }

        // ✅ 返回导入统计结果
        Map<String, Object> result = new HashMap<>();
        result.put("新增", addCount);
        result.put("更新", updateCount);
        result.put("跳过", skipCount);
        result.put("总计", list.size());

        System.out.println("Excel 导入完成统计：" + result);
        return result;
    }

    /**
     * 将 Map<String,Object> 规范化为 Map<String,String> 以避免类型差异影响比较
     */
    private static Map<String, String> normalizeMap(Map<String, Object> map) {
        Map<String, String> normalized = new HashMap<>();
        if (map != null) {
            for (Map.Entry<String, Object> e : map.entrySet()) {
                normalized.put(e.getKey(), e.getValue() == null ? "" : e.getValue().toString().trim());
            }
        }
        return normalized;
    }
}
