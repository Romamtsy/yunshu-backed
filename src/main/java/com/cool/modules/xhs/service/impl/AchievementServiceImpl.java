package com.cool.modules.xhs.service.impl;

import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.xhs.entity.AchievementEntity;
import com.cool.modules.xhs.mapper.AchievementMapper;
import com.cool.modules.xhs.service.AchievementService;
import com.cool.modules.xhs.entity.BimonthBaseEntity;
import com.cool.modules.xhs.mapper.BimonthBaseMapper;
import com.mybatisflex.core.query.QueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * 小红书 - 拿点策略计算
 * 计算逻辑完全对齐 Excel SUMIFS 行为：
 *  - 基础：按层级 level_type 求和
 *  - 任务：按 level_type + is_task=是 求和
 *  - 新开：is_new_open=是 求和
 *  - spu+x1+x2：全表总和
 *  - 年度y：全表总和
 */



@Service
public class AchievementServiceImpl
        extends BaseServiceImpl<AchievementMapper, AchievementEntity>
        implements AchievementService {

    @Resource
    private BimonthBaseMapper bimonthBaseMapper;

    /* =====================================================
     * 初始化模板 —— 写入固定点位 fixedRate，不写 pointRate
     * ===================================================== */
    @Override
    public void initCycle(String cycle) {

        List<AchievementEntity> existList = list(
                QueryWrapper.create().eq(AchievementEntity::getCycle, cycle)
        );

        List<AchievementEntity> template = buildTemplate(cycle);

        Map<String, AchievementEntity> existMap = new HashMap<>();
        for (AchievementEntity e : existList) {
            existMap.put(e.getModule() + "_" + e.getType(), e);
        }

        for (AchievementEntity tpl : template) {
            String key = tpl.getModule() + "_" + tpl.getType();

            if (existMap.containsKey(key)) {
                // ★ 更新已有行的固定点位（重要）
                AchievementEntity old = existMap.get(key);
                old.setFixedRate(tpl.getFixedRate());
                old.setPointRate(tpl.getFixedRate());
                updateById(old);
            } else {
                // ★ 插入缺失项
                save(tpl);
            }
        }
    }


    /* =====================================================
     * 构建策略模板（只写 fixedRate）
     * ===================================================== */
    private List<AchievementEntity> buildTemplate(String cycle) {
        List<AchievementEntity> list = new ArrayList<>();

        // 基础固定点位（按你 Excel 给的）
        add(list, cycle, "基础", "18w-",     0.00);
        add(list, cycle, "基础", "18-60w",   0.01);
        add(list, cycle, "基础", "60w+",     0.03);

        // 任务固定点位（你的要求是：任务点位根据完成率自动变，但基础固定值如下）
        add(list, cycle, "任务", "18w-",     0.01);
        add(list, cycle, "任务", "18-60w",   0.02);
        add(list, cycle, "任务", "60w+",     0.02);

        // SPU = 0.5% + 7.5% * 73%     → 固定值一开始不算，给 0.00，计算时重新算
        add(list, cycle, "spu+x1+x2", null, 0.00);

        // 年度 y = 2%
        add(list, cycle, "年度y", null, 0.02);

        // 新开 = 7%
        add(list, cycle, "新开", null, 0.07);

        return list;
    }

    private void add(List<AchievementEntity> list,
                     String cycle, String module, String type, Double fixedRate) {

        AchievementEntity e = new AchievementEntity();
        e.setCycle(cycle);
        e.setModule(module);
        e.setType(type);
        e.setFixedRate(fixedRate);   // ★ 固定点位写入
        e.setPointRate(fixedRate);   // 初始实际点位 = 固定点位
        list.add(e);
    }


    /**
     * 一键全流程计算：
     * 1. 若模板不存在 -> 自动初始化
     * 2. 若存在但缺失项 -> 自动补齐模板
     * 3. 若目标为空 -> 自动填 0（或保持 null）
     * 4. 根据基础表计算所有金额
     * 5. 自动保存
     */

// 默认 73%（0.73）
    public double spuRatio = 0.73;



    @Override
    public void calculate(String cycle) {

        if (cycle == null) return;

        /* =====================================================
         * ① 模板初始化 / 自动补齐
         * ===================================================== */
        List<AchievementEntity> list = list(
                QueryWrapper.create().eq(AchievementEntity::getCycle, cycle)
        );

        if (list.isEmpty()) {
            initCycle(cycle);
        } else {
            initCycle(cycle); // 自动补齐缺项
        }

        list = list(QueryWrapper.create().eq(AchievementEntity::getCycle, cycle));

        /* =====================================================
         * ② 查询基础业务数据
         * ===================================================== */
        List<BimonthBaseEntity> bases = bimonthBaseMapper.selectListByQuery(
                QueryWrapper.create().eq(BimonthBaseEntity::getCycle, cycle)
        );

        if (bases.isEmpty()) {
            for (AchievementEntity e : list) {
                e.setBaseAmount(BigDecimal.ZERO);
                e.setActualAmount(BigDecimal.ZERO);
                e.setMoney(BigDecimal.ZERO);
                e.setCompletionRate(0D);
                e.setPointRate(e.getFixedRate());
                updateById(e);
            }
            return;
        }

        /* =====================================================
         * ③ SUMIFS 汇总
         * ===================================================== */
        BigDecimal totalSum = BigDecimal.ZERO;
        BigDecimal totalTaskSum = BigDecimal.ZERO;     // ★ 全局 actual_amount
        BigDecimal newOpenSum = BigDecimal.ZERO;

        Map<String, BigDecimal> sumBaseLevel = new HashMap<>();
        Map<String, BigDecimal> sumTaskLevel = new HashMap<>();

        for (BimonthBaseEntity b : bases) {

            BigDecimal amt = b.getJjCashAmount() == null ? BigDecimal.ZERO : b.getJjCashAmount();
            String level = b.getLevelType();
            String isTask = b.getIsTask();
            String isNewOpen = b.getIsNewOpen();

            totalSum = totalSum.add(amt);

            if (level != null) {
                sumBaseLevel.merge(level, amt, BigDecimal::add);
            }

// ===== 任务完成额：仍然只算 is_task = 是 =====
            if ("是".equals(isTask)) {
                totalTaskSum = totalTaskSum.add(amt);
            }

// ===== 任务基数：不再看 is_task，只看层级 =====
            if (level != null) {
                sumTaskLevel.merge(level, amt, BigDecimal::add);
            }


            if ("是".equals(isNewOpen)) {
                newOpenSum = newOpenSum.add(amt);
            }
        }

        /* =====================================================
         * ④ 计算统一完成率 completion_rate
         * ===================================================== */
        Double completionRate = 0D;
        BigDecimal targetAmount = null;

        // 找任意任务模块的目标金额（全表一致）
        for (AchievementEntity e : list) {
            if ("任务".equals(e.getModule())) {
                targetAmount = e.getTargetAmount();
                break;
            }
        }

        if (targetAmount != null && targetAmount.compareTo(BigDecimal.ZERO) > 0) {
            completionRate = totalTaskSum
                    .divide(targetAmount, 6, RoundingMode.HALF_UP)
                    .doubleValue();
        }

        /* =====================================================
         * ⑤ 行级计算（actual、completion_rate 全表统一）
         * ===================================================== */
        for (AchievementEntity e : list) {

            String module = e.getModule();
            String type = e.getType();

            BigDecimal base = BigDecimal.ZERO;

            switch (module) {
                case "基础":
                    base = sumBaseLevel.getOrDefault(type, BigDecimal.ZERO);
                    e.setPointRate(e.getFixedRate()); // 基础不参与完成率
                    break;

                case "任务":
                    base = sumTaskLevel.getOrDefault(type, BigDecimal.ZERO);

                    // ★ 任务实际点位 = 固定点位 × completionRate
                    double taskPoint = e.getFixedRate() * completionRate;

                    // 保留 4 位小数，前端显示两位
                    taskPoint = BigDecimal.valueOf(taskPoint)
                            .setScale(4, RoundingMode.HALF_UP)
                            .doubleValue();

                    e.setPointRate(taskPoint);
                    break;

                case "新开":
                    base = newOpenSum;
                    e.setPointRate(e.getFixedRate());
                    break;

                case "spu+x1+x2":
                    base = totalSum;

                    // ★ spu = 0.5% + 7.5% × ratio
                    double spuPoint = 0.005 + 0.075 * spuRatio;

                    spuPoint = BigDecimal.valueOf(spuPoint)
                            .setScale(4, RoundingMode.HALF_UP)
                            .doubleValue();

                    e.setPointRate(spuPoint);
                    break;

                case "年度y":
                    base = totalSum;
                    e.setPointRate(e.getFixedRate());
                    break;
            }

            e.setBaseAmount(base);

            // ★★★★★ 全表统一 actual_amount
            e.setActualAmount(totalTaskSum);

            // ★★★★★ 全表统一 completion_rate
            e.setCompletionRate(completionRate);

            // 金额 = base × pointRate
            e.setMoney(base.multiply(BigDecimal.valueOf(e.getPointRate())));

            updateById(e);
        }
    }


    /* =====================================================
     * 查询 distinct 双月
     * ===================================================== */
    @Override
    public List<String> getDistinctCycles() {
        return list(QueryWrapper.create()
                .select(AchievementEntity::getCycle)
                .groupBy(AchievementEntity::getCycle))
                .stream()
                .map(AchievementEntity::getCycle)
                .map(this::normalizeCycle)   // ★★★ 在这里统一修复格式
                .toList();
    }



    /* =====================================================
     * 新增双月 —— 创建模板 + 写入统一业绩目标（BigDecimal 版本）
     * ===================================================== */
    @Override
    public void addCycle(String cycle, BigDecimal targetAmount) {

        if (cycle == null || targetAmount == null) {
            return;
        }

        // 判断该双月是否已存在
        List<AchievementEntity> exist = list(
                QueryWrapper.create().eq(AchievementEntity::getCycle, cycle)
        );

        // 若不存在 → 初始化模板
        if (exist.isEmpty()) {
            initCycle(cycle);
        }

        // 不管如何都写入统一目标金额
        List<AchievementEntity> all = list(
                QueryWrapper.create().eq(AchievementEntity::getCycle, cycle)
        );

        for (AchievementEntity e : all) {
            e.setTargetAmount(targetAmount);
            updateById(e);
        }
    }


    /* =====================================================
     * 修改双月 —— 更新所有 targetAmount（BigDecimal 版本）
     * ===================================================== */
    @Override
    public void editCycle(String cycle, BigDecimal targetAmount) {

        if (cycle == null || targetAmount == null) {
            return;
        }

        List<AchievementEntity> all = list(
                QueryWrapper.create().eq(AchievementEntity::getCycle, cycle)
        );

        for (AchievementEntity e : all) {
            e.setTargetAmount(targetAmount);
            updateById(e);
        }
    }


    private String normalizeCycle(String c) {
        // 匹配错误格式：2025-09月-10月
        if (c.matches("\\d{4}-\\d{2}月-\\d{2}月")) {
            String year = c.substring(0, 4);
            return year + "年" + c.substring(5);
        }
        return c;
    }





}

