package com.cool.modules.tiktok.service.impl;

import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.tiktok.entity.AdLocalMoneyEntity;
import com.cool.modules.tiktok.mapper.AdLocalMoneyMapper;
import com.cool.modules.tiktok.service.AdLocalMoneyService;
import com.mybatisflex.core.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;

/**
 * 抖音-AD本地推真实拿点数据
 */
@Service
public class AdLocalMoneyServiceImpl extends BaseServiceImpl<AdLocalMoneyMapper, AdLocalMoneyEntity> implements AdLocalMoneyService {

    private static final Logger log = LoggerFactory.getLogger(AdLocalMoneyServiceImpl.class);

    @Override
    public Map<String, Object> importData(List<AdLocalMoneyEntity> list) {
        Map<String, Object> result = new HashMap<>();

        if (list == null || list.isEmpty()) {
            result.put("total", 0);
            result.put("inserted", 0);
            result.put("updated", 0);
            result.put("skipped", 0);
            result.put("message", "未接收到任何导入数据");
            return result;
        }

        int insertCount = 0;
        int updateCount = 0;
        int skipCount = 0;

        for (AdLocalMoneyEntity item : list) {
            if (item.getCustomerName() == null || item.getCustomerName().trim().isEmpty()) {
                skipCount++;
                continue;
            }

            String platform = item.getPlatform() == null ? "" : item.getPlatform().trim();

            AdLocalMoneyEntity exist = getOne(QueryWrapper.create()
                    .eq("customer_name", item.getCustomerName())
                    .eq("platform", platform));

            if (exist == null) {
                save(item);
                insertCount++;
                log.info("【新增】客户={} 平台={} getMoney={} cost={} rebateRate={}",
                        item.getCustomerName(), platform,
                        item.getGetMoney(), item.getCost(), item.getRebateRate());
            } else {
                // 检查差异并记录变化字段
                List<String> diffs = new ArrayList<>();

                if (!numberEquals(item.getGetMoney(), exist.getGetMoney())) {
                    diffs.add(String.format("getMoney: %s -> %s", exist.getGetMoney(), item.getGetMoney()));
                }
                if (!numberEquals(item.getCost(), exist.getCost())) {
                    diffs.add(String.format("cost: %s -> %s", exist.getCost(), item.getCost()));
                }
                if (!stringEquals(item.getRebateRate(), exist.getRebateRate())) {
                    diffs.add(String.format("rebateRate: %s -> %s", exist.getRebateRate(), item.getRebateRate()));
                }

                if (!diffs.isEmpty()) {
                    item.setId(exist.getId());
                    updateById(item);
                    updateCount++;
                    log.info("【更新】客户={} 平台={} {}", item.getCustomerName(), platform, String.join(", ", diffs));
                } else {
                    skipCount++;
                    log.debug("【跳过】数据未变化：客户={} 平台={}", item.getCustomerName(), platform);
                }
            }
        }

        log.info("【导入完成】总数={}，新增={}，更新={}，跳过={}", list.size(), insertCount, updateCount, skipCount);

        result.put("total", list.size());
        result.put("inserted", insertCount);
        result.put("updated", updateCount);
        result.put("skipped", skipCount);
        result.put("message", String.format("导入完成：共 %d 条，新增 %d 条，更新 %d 条，跳过 %d 条",
                list.size(), insertCount, updateCount, skipCount));
        return result;
    }

    /**
     * 数值比较，允许微小误差（默认 0.01）
     */
    private boolean numberEquals(Object a, Object b) {
        if (a == null && b == null) return true;
        if (a == null || b == null) return false;
        try {
            BigDecimal x = new BigDecimal(a.toString());
            BigDecimal y = new BigDecimal(b.toString());
            BigDecimal diff = x.subtract(y).abs();
            return diff.compareTo(new BigDecimal("0.01")) <= 0; // 容差 0.01
        } catch (Exception e) {
            return a.equals(b);
        }
    }

    /**
     * 字符串比较（忽略空格、null）
     */
    private boolean stringEquals(Object a, Object b) {
        if (a == null && b == null) return true;
        if (a == null || b == null) return false;
        return a.toString().trim().equals(b.toString().trim());
    }


}
