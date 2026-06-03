package com.cool.modules.xhs.service.impl;

import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.x2.entity.TargetDetailEntity;
import com.cool.modules.x2.mapper.TargetDetailMapper;
import com.cool.modules.xhs.entity.BimonthBaseEntity;
import com.cool.modules.xhs.entity.FlowCustomerEntity;
import com.cool.modules.xhs.entity.NewOpenEntity;
import com.cool.modules.xhs.entity.NowDoubleSelfEntity;
import com.cool.modules.xhs.mapper.BimonthBaseMapper;
import com.cool.modules.xhs.mapper.FlowCustomerMapper;
import com.cool.modules.xhs.mapper.NewOpenMapper;
import com.cool.modules.xhs.mapper.NowDoubleSelfMapper;
import com.cool.modules.xhs.service.BimonthBaseService;
import com.mybatisflex.core.query.QueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

/**
 * 小红书 - 双月基础明细基表生成逻辑
 */
@Service
public class BimonthBaseServiceImpl
        extends BaseServiceImpl<BimonthBaseMapper, BimonthBaseEntity>
        implements BimonthBaseService {

    @Resource
    private TargetDetailMapper targetDetailMapper;

    @Resource
    private FlowCustomerMapper flowCustomerMapper;

    @Resource
    private NewOpenMapper newOpenMapper;

    @Resource
    private NowDoubleSelfMapper nowDoubleSelfMapper;

    /**
     * 全量构建双月基表
     * 从 xhs_target_detail 中读取全部数据并按双月聚合生成
     */
    @Override
    public void generateAllBase() {

        List<TargetDetailEntity> allDetails = targetDetailMapper.selectListByQuery(
                QueryWrapper.create()
        );
        if (allDetails.isEmpty()) return;

        // 按双月聚合（格式：2025年09-10月）
        Map<String, List<TargetDetailEntity>> cycleMap = allDetails.stream()
                .filter(td -> td.getDateKey() != null)
                .collect(Collectors.groupingBy(td -> buildCycleByDate(td.getDateKey())));

        cycleMap.forEach(this::generateBaseForCycle);
    }

    /**
     * 生成某个双月周期的数据
     */
    private void generateBaseForCycle(String cycle, List<TargetDetailEntity> details) {

        // 删除旧记录
        remove(QueryWrapper.create().eq(BimonthBaseEntity::getCycle, cycle));
        if (details.isEmpty()) return;

        // 预加载附属信息
        Map<String, FlowMark> flowMarkMap = loadFlowMarkMap(cycle);
        Set<String> newOpenSet = loadNewOpenSet(cycle);
        Map<String, String> tagMap = loadTagMap(cycle);

        // 汇总主体整体消耗
        Map<String, BigDecimal> companyCostMap = new HashMap<>();
        for (TargetDetailEntity td : details) {
            String brand = td.getBrandCompanyName();
            if (brand == null) continue;

            BigDecimal jj = td.getJjCashAmount() == null ? BigDecimal.ZERO : td.getJjCashAmount();
            companyCostMap.merge(cycle + "|" + brand, jj, BigDecimal::add);
        }

        // 聚合子账号基础数据
        Map<String, BimonthBaseEntity> baseMap = new LinkedHashMap<>();
        for (TargetDetailEntity td : details) {

            String brand = td.getBrandCompanyName();
            String sellerId = td.getVirtualSellerId();
            if (brand == null || sellerId == null) continue;

            String key = cycle + "|" + brand + "|" + sellerId;

            BimonthBaseEntity base = baseMap.computeIfAbsent(key, k -> {
                BimonthBaseEntity b = new BimonthBaseEntity();
                b.setCycle(cycle);
                b.setBrandCompanyName(brand);
                b.setVirtualSellerId(sellerId);
                b.setPlatform(td.getPlatform());
                b.setFirstAdIndustryName(td.getFirstAdIndustryName());
                b.setSecondAdIndustryName(td.getSecondAdIndustryName());
                b.setVirtualSellerName(td.getVirtualSellerName());
                b.setJjCashAmount(BigDecimal.ZERO);
                return b;
            });

            BigDecimal jj = td.getJjCashAmount() == null ? BigDecimal.ZERO : td.getJjCashAmount();
            base.setJjCashAmount(base.getJjCashAmount().add(jj));
        }

        // 补充标记字段
        for (BimonthBaseEntity base : baseMap.values()) {

            String brand = base.getBrandCompanyName();

            // 主体总消耗
            BigDecimal companyCost = companyCostMap.getOrDefault(cycle + "|" + brand, BigDecimal.ZERO);
            base.setCompanyCostAll(companyCost);

            // 层级
            base.setLevelType(calcLevelType(companyCost));

            // 流转、任务标记（flow_customer）
            FlowMark fm = flowMarkMap.getOrDefault(brand, FlowMark.EMPTY);
            base.setIsFlow(fm.isFlow ? "是" : "否");

            boolean finalTaskFlag = flowMarkMap.containsKey(brand) ? fm.isTask : true;
            base.setIsTask(finalTaskFlag ? "是" : "否");

            // 新开主体标记（new_customer）
            base.setIsNewOpen(newOpenSet.contains(brand) ? "是" : "否");

            // 标签
            String tagKey = base.getVirtualSellerId() + "|" + base.getPlatform();
            base.setTag(tagMap.getOrDefault(tagKey, ""));
        }

        // 批量入库
        saveBatch(new ArrayList<>(baseMap.values()));
    }

    /**
     * 层级判断规则：
     * < 18w → 18w-
     * 18-60w → 18-60w
     * >= 60w → 60w+
     */
    private String calcLevelType(BigDecimal v) {
        if (v == null) v = BigDecimal.ZERO;

        if (v.compareTo(new BigDecimal("180000")) < 0) return "18w-";
        if (v.compareTo(new BigDecimal("600000")) < 0) return "18-60w";
        return "60w+";
    }

    /**
     * 将 LocalDate 转换为双月格式（补齐两位月份）
     * 例：9 → 09
     */
    private String buildCycleByDate(LocalDate date) {
        int year = date.getYear();
        int month = date.getMonthValue();

        int start = (month % 2 == 1) ? month : month - 1;
        int end = start + 1;

        return String.format("%d年%02d-%02d月", year, start, end);
    }

    /**
     * 加载流转 + 任务标记
     * 原表周期格式可能无前导 0，因此需要标准化
     */
    private Map<String, FlowMark> loadFlowMarkMap(String cycle) {

        List<FlowCustomerEntity> list = flowCustomerMapper.selectListByQuery(QueryWrapper.create());
        Map<String, FlowMark> map = new HashMap<>();

        for (FlowCustomerEntity fc : list) {
            if (fc.getCustomerGroup() == null || fc.getCycle() == null) continue;

            String normalized = normalizeFlowCycle(fc.getCycle());
            if (!cycle.equals(normalized)) continue;

            FlowMark mark = map.computeIfAbsent(fc.getCustomerGroup(), k -> new FlowMark());
            mark.isFlow = true;
            mark.isTask = (fc.getIsIncluded() != null && fc.getIsIncluded() == 1);
        }
        return map;
    }

    /**
     * 新开主体判断：
     * - 首消双月 = 是
     * - 下一双月 = 是
     */
    private Set<String> loadNewOpenSet(String cycle) {

        List<NewOpenEntity> list = newOpenMapper.selectListByQuery(QueryWrapper.create());
        Set<String> result = new HashSet<>();

        String prevCycle = getPrevCycle(cycle);

        for (NewOpenEntity ne : list) {
            if (ne.getCompanyName() == null || ne.getCycle() == null) continue;

            String normalized = normalizeNewCustomerCycle(ne.getCycle());


            if (cycle.equals(normalized) || prevCycle.equals(normalized)) {
                result.add(ne.getCompanyName());
            }
        }
        return result;
    }

    /**
     * 标签直接按 belong_month 匹配
     */
    private Map<String, String> loadTagMap(String cycle) {

        List<NowDoubleSelfEntity> list = nowDoubleSelfMapper.selectListByQuery(
                QueryWrapper.create().eq(NowDoubleSelfEntity::getBelongMonth, cycle)
        );

        Map<String, String> map = new HashMap<>();
        for (NowDoubleSelfEntity ds : list) {
            if (ds.getSubAccountId() == null || ds.getPlatform() == null) continue;
            map.put(ds.getSubAccountId() + "|" + ds.getPlatform(),
                    ds.getTag() == null ? "" : ds.getTag());
        }
        return map;
    }

    /**
     * FlowCustomer 原格式：2025年5月-6月 → 2025年05-06月
     */
    private String normalizeFlowCycle(String raw) {
        Pattern p = Pattern.compile("^(\\d{4})年(\\d{1,2})月-(\\d{1,2})月$");
        Matcher m = p.matcher(raw);
        if (!m.matches()) return raw;
        return String.format("%s年%02d-%02d月", m.group(1),
                Integer.parseInt(m.group(2)),
                Integer.parseInt(m.group(3)));
    }

    /**
     * NewCustomer 原格式：2025_m3_4 → 2025年03-04月
     */
    private String normalizeNewCustomerCycle(String raw) {
        Pattern p = Pattern.compile("^(\\d{4})_m(\\d{1,2})_(\\d{1,2})$");
        Matcher m = p.matcher(raw);
        if (!m.matches()) return raw;
        return String.format("%s年%02d-%02d月", m.group(1),
                Integer.parseInt(m.group(2)),
                Integer.parseInt(m.group(3)));
    }

    /**
     * 计算下一个双月，例如：
     * 2025年09-10月 → 2025年11-12月
     */
    private String getNextCycle(String cycle) {
        Pattern p = Pattern.compile("^(\\d{4})年(\\d{2})-(\\d{2})月$");
        Matcher m = p.matcher(cycle);
        if (!m.matches()) return cycle;

        int year = Integer.parseInt(m.group(1));
        int start = Integer.parseInt(m.group(2));

        start += 2;
        if (start > 12) {
            start -= 12;
            year++;
        }
        return String.format("%d年%02d-%02d月", year, start, start + 1);
    }

    /**
     * 计算上一个双月，例如：
     * 2025年09-10月 → 2025年07-08月
     */
    private String getPrevCycle(String cycle) {
        Pattern p = Pattern.compile("^(\\d{4})年(\\d{2})-(\\d{2})月$");
        Matcher m = p.matcher(cycle);
        if (!m.matches()) return cycle;

        int year = Integer.parseInt(m.group(1));
        int start = Integer.parseInt(m.group(2));

        start -= 2;
        if (start <= 0) {
            start += 12;
            year--;
        }
        return String.format("%d年%02d-%02d月", year, start, start + 1);
    }


    /**
     * 流转标记对象
     */
    private static class FlowMark {
        boolean isFlow;
        boolean isTask;
        static final FlowMark EMPTY = new FlowMark();
    }
}
