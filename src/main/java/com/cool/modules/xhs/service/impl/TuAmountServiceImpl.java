package com.cool.modules.xhs.service.impl;

import com.alibaba.fastjson2.JSON;
import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.finance.entity.SharedWalletEntity;
import com.cool.modules.finance.mapper.SharedWalletMapper;
import com.cool.modules.x2.entity.TargetDetailEntity;
import com.cool.modules.x2.mapper.TargetDetailMapper;
import com.cool.modules.xhs.entity.PoliceEntity;
import com.cool.modules.xhs.entity.TuAmountEntity;
import com.cool.modules.xhs.mapper.PoliceMapper;
import com.cool.modules.xhs.mapper.TuAmountMapper;
import com.cool.modules.xhs.mapper.NowDoubleSelfMapper;
import com.cool.modules.xhs.service.TuAmountService;
import com.mybatisflex.core.query.QueryWrapper;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Data;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

import cn.hutool.json.JSONObject;
import java.util.Map;
import java.util.HashMap;



/**
 * 小红书-真实吐点（结算引擎）
 */
@Service
public class TuAmountServiceImpl
        extends BaseServiceImpl<TuAmountMapper, TuAmountEntity>
        implements TuAmountService {

    private static final Logger log = LoggerFactory.getLogger(TuAmountServiceImpl.class);

    @Resource
    private TargetDetailMapper targetDetailMapper;
    @Resource
    private SharedWalletMapper sharedWalletMapper;
    @Resource
    private PoliceMapper policeMapper;

    @Resource
    private NowDoubleSelfMapper xhsDoubleSelfMapper;


    private static final DateTimeFormatter WALLET_DATE_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /**
     * 充值确认容忍天数
     * 例：消耗日=8/31，容忍1天 → 允许 9/1，不允许 9/2
     */
    private static final int RECHARGE_GRACE_DAYS = 1;

    /* =========================
       全量结算
     ========================= */

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void settleAll() {

        log.info("【吐点结算】开始【全量】结算");

        this.getMapper().deleteByQuery(
                QueryWrapper.create().where("1 = 1")
        );

        log.info("【吐点结算】结果表已清空");

        List<String> subAccountIds =
                targetDetailMapper.selectListByQuery(
                                QueryWrapper.create()
                                        .select("distinct virtual_seller_id")
                        ).stream()
                        .map(TargetDetailEntity::getVirtualSellerId)
                        .filter(Objects::nonNull)
                        .toList();

        int total = subAccountIds.size();
        int step = Math.max(1, total / 20);
        int index = 0;

        for (String subAccountId : subAccountIds) {
            index++;
            settleOneSubAccount(subAccountId);

            if (index % step == 0 || index == total) {
                log.info("【吐点结算】进度 {}/{}，最近子账号={}",
                        index, total, subAccountId);
            }
        }

        log.info("【吐点结算】全量结算完成");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void settleOne(String virtualSellerId) {

        this.remove(
                QueryWrapper.create()
                        .eq("virtual_seller_id", virtualSellerId)
        );

        settleOneSubAccount(virtualSellerId);
    }

    /* =========================
       单子账号 FIFO 核心
     ========================= */

    private void settleOneSubAccount(String virtualSellerId) {

        List<TargetDetailEntity> consumes =
                targetDetailMapper.selectListByQuery(
                        QueryWrapper.create()
                                .eq("virtual_seller_id", virtualSellerId)
                                .orderBy("date_key", true)
                );

        if (consumes.isEmpty()) {
            return;
        }

        List<SharedWalletEntity> wallets =
                sharedWalletMapper.selectListByQuery(
                        QueryWrapper.create()
                                .eq("platform", "小红书")
                                .eq("payment_type", "转账")
                                .eq("wallet_type", "现金")
                                .eq("account_id", virtualSellerId)
                                .orderBy("date_key", true)
                );

        List<Event> events = buildEvents(consumes, wallets);

        Deque<RechargeLot> pool = new ArrayDeque<>();
        Set<Integer> movedRechargeIndex = new HashSet<>();

        for (int i = 0; i < events.size(); i++) {

            Event e = events.get(i);

            if (e.type == EventType.RECHARGE && movedRechargeIndex.contains(i)) {
                continue;
            }

            switch (e.type) {
                case RECHARGE -> addRecharge(pool, e, virtualSellerId);
                case REFUND -> refund(pool, e.amount);
                case CONSUME -> consume(pool, e, events, i, virtualSellerId, movedRechargeIndex);
            }
        }
    }

    /* ====================== 事件构建 ====================== */

    private List<Event> buildEvents(List<TargetDetailEntity> consumes,
                                    List<SharedWalletEntity> wallets) {

        List<Event> list = new ArrayList<>();

        for (SharedWalletEntity w : wallets) {
            if (w.getRecharge() == null) continue;

            BigDecimal raw = BigDecimal.valueOf(w.getRecharge());

            Event e = new Event();
            e.date = LocalDate.parse(w.getDateKey(), WALLET_DATE_FMT);
            e.amount = raw.abs();
            e.type = raw.compareTo(BigDecimal.ZERO) < 0
                    ? EventType.RECHARGE
                    : EventType.REFUND;
            list.add(e);
        }

        for (TargetDetailEntity c : consumes) {
            if (c.getJjCashAmount() == null ||
                    c.getJjCashAmount().compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }

            Event e = new Event();
            e.type = EventType.CONSUME;
            e.date = c.getDateKey();
            e.amount = c.getJjCashAmount();
            e.consume = c;
            list.add(e);
        }

        list.sort(Comparator
                .comparing((Event e) -> e.date)
                .thenComparing(e -> e.type.order));

        return list;
    }

    /* ====================== 充值 / 退款 / 消耗 ====================== */

    private void addRecharge(Deque<RechargeLot> pool, Event e, String subAccountId) {

        BigDecimal monthRate = getMonthRate(e.date, subAccountId);
        BigDecimal biMonthRate = getBiMonthRate(e.date, subAccountId);

        pool.addLast(new RechargeLot(
                e.date,
                e.amount,
                monthRate,
                biMonthRate
        ));
    }

    private void refund(Deque<RechargeLot> pool, BigDecimal refund) {
        while (refund.compareTo(BigDecimal.ZERO) > 0) {
            RechargeLot lot = pool.peekFirst();
            if (lot == null) {
                throw new RuntimeException("退款余额不足");
            }
            BigDecimal used = refund.min(lot.remain);
            lot.remain = lot.remain.subtract(used);
            refund = refund.subtract(used);
            if (lot.remain.compareTo(BigDecimal.ZERO) == 0) {
                pool.pollFirst();
            }
        }
    }

    /**
     * 消耗：支持“次日充值容忍”
     */
    private void consume(Deque<RechargeLot> pool,
                         Event e,
                         List<Event> events,
                         int consumeIndex,
                         String subAccountId,
                         Set<Integer> movedRechargeIndex) {

        BigDecimal need = e.amount;
        TargetDetailEntity c = e.consume;

        BigDecimal totalAtConsumeDay = pool.stream()
                .filter(lot -> !lot.rechargeDate.isAfter(e.date))
                .map(lot -> lot.remain)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        boolean usedGraceRecharge = false;

        if (totalAtConsumeDay.compareTo(need) < 0) {

            LocalDate graceEnd = e.date.plusDays(RECHARGE_GRACE_DAYS);

            BigDecimal movedAmount = pullFutureRechargesIntoPool(
                    pool, events, consumeIndex, subAccountId,
                    movedRechargeIndex, e.date, graceEnd
            );

            if (movedAmount.compareTo(BigDecimal.ZERO) > 0) {
                usedGraceRecharge = true;
            }

            BigDecimal newTotal = pool.stream()
                    .map(lot -> lot.remain)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            if (newTotal.compareTo(need) < 0) {
                TuAmountEntity tu = buildBaseTu(c);
                tu.setCost(e.amount);
                tu.setRebateAmount(BigDecimal.ZERO);
                tu.setBiMonthRebateAmount(BigDecimal.ZERO);
                tu.setTotalAmount(BigDecimal.ZERO);

                Map<String, Object> detail = new LinkedHashMap<>();
                detail.put("说明", "余额不足，且容忍期内无有效充值");
                detail.put("消耗日期", e.date);
                detail.put("容忍天数", RECHARGE_GRACE_DAYS);
                detail.put("需要金额", need);
                detail.put("可用余额(<=当日)", totalAtConsumeDay);

                tu.setRebateDetailJson(JSON.toJSONString(detail));
                save(tu);
                return;
            }
        }

        BigDecimal monthSum = BigDecimal.ZERO;
        BigDecimal biMonthSum = BigDecimal.ZERO;
        List<RebatePiece> pieces = new ArrayList<>();

        while (need.compareTo(BigDecimal.ZERO) > 0) {

            RechargeLot lot = pool.peekFirst();
            if (lot == null) {
                throw new IllegalStateException("结算异常：池子为空但仍需扣减");
            }

            BigDecimal used = need.min(lot.remain);

            BigDecimal monthRebate = calcRebateByInclusiveCost(used, lot.monthRate);
            BigDecimal biMonthRebate = calcRebateByInclusiveCost(used, lot.biMonthRate);

            monthSum = monthSum.add(monthRebate);
            biMonthSum = biMonthSum.add(biMonthRebate);


            pieces.add(new RebatePiece(
                    lot.rechargeDate,
                    used,
                    lot.monthRate,
                    lot.biMonthRate,
                    monthRebate,
                    biMonthRebate
            ));

            lot.remain = lot.remain.subtract(used);
            need = need.subtract(used);

            if (lot.remain.compareTo(BigDecimal.ZERO) == 0) {
                pool.pollFirst();
            }
        }

        TuAmountEntity tu = buildBaseTu(c);
        tu.setCost(e.amount);
        tu.setRebateAmount(monthSum);
        tu.setBiMonthRebateAmount(biMonthSum);

        // ===== 新增：总和金额计算 =====
        boolean selfOperate = isSelfOperate(
                c.getVirtualSellerId(),
                c.getPlatform(),
                c.getDateKey()
        );

        BigDecimal totalAmount = selfOperate
                ? monthSum.add(biMonthSum)
                : monthSum;

        tu.setTotalAmount(totalAmount);

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("是否跨日结算", usedGraceRecharge);

        if (usedGraceRecharge) {
            detail.put("消耗日期", e.date);
            detail.put("容忍天数", RECHARGE_GRACE_DAYS);
            detail.put("说明", "本次消耗发生时余额不足，已使用次日到账充值完成结算");
        }

        // ✅ 关键修改：把明细对象转成中文字段 Map 列表再落库
        detail.put("明细", toCnPieces(pieces));

        tu.setRebateDetailJson(JSON.toJSONString(detail));
        save(tu);
    }


    /**
     * 返点金额（含返点消耗拆分口径）：
     * rebate = cost / (1 + rate) * rate
     *
     * 例：cost=1000, rate=0.05 => 1000/1.05*0.05=47.62
     */
    private BigDecimal calcRebateByInclusiveCost(BigDecimal cost, BigDecimal rate) {
        if (cost == null || rate == null) {
            return BigDecimal.ZERO;
        }
        if (rate.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }

        // cost / (1 + rate)
        BigDecimal base = cost.divide(
                BigDecimal.ONE.add(rate),
                6,
                RoundingMode.HALF_UP
        );

        // * rate => rebate
        return base.multiply(rate)
                .setScale(2, RoundingMode.HALF_UP);
    }


    /**
     * 把 RebatePiece 列表转换为“中文字段名”的 Map 列表，用于落库 JSON
     * 目的：数据库里明细字段可读、可审计，不再输出英文 key
     */
    private List<Map<String, Object>> toCnPieces(List<RebatePiece> pieces) {
        List<Map<String, Object>> list = new ArrayList<>();
        if (pieces == null || pieces.isEmpty()) {
            return list;
        }

        for (RebatePiece p : pieces) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("返点来源日期", p.getRechargeDate());
            m.put("消耗金额", p.getAmount());
            m.put("月返点比例", p.getMonthRebateRate());
            m.put("双月返点比例", p.getBiMonthRebateRate());
            m.put("月返点金额", p.getMonthRebateAmount());
            m.put("双月返点金额", p.getBiMonthRebateAmount());
            list.add(m);
        }
        return list;
    }

    private BigDecimal pullFutureRechargesIntoPool(Deque<RechargeLot> pool,
                                                   List<Event> events,
                                                   int consumeIndex,
                                                   String subAccountId,
                                                   Set<Integer> movedRechargeIndex,
                                                   LocalDate consumeDate,
                                                   LocalDate graceEnd) {

        BigDecimal moved = BigDecimal.ZERO;

        for (int j = consumeIndex + 1; j < events.size(); j++) {

            Event future = events.get(j);

            if (future.date.isAfter(graceEnd)) {
                break;
            }

            if (!future.date.isAfter(consumeDate)) {
                continue;
            }

            if (future.type != EventType.RECHARGE) {
                continue;
            }

            if (movedRechargeIndex.contains(j)) {
                continue;
            }

            addRecharge(pool, future, subAccountId);
            movedRechargeIndex.add(j);
            moved = moved.add(future.amount);
        }

        return moved;
    }

    /* ====================== 点位 ====================== */

    private BigDecimal getMonthRate(LocalDate date, String subAccountId) {
        PoliceEntity p = policeMapper.selectOneByQuery(
                QueryWrapper.create().eq("sub_account_id", subAccountId)
        );
        if (p == null || p.getMonthRebate() == null) {
            return BigDecimal.ZERO;
        }

        return p.getMonthRebate().stream()
                .filter(r -> !date.isBefore(r.getStartDate())
                        && !date.isAfter(r.getEndDate()))
                .map(r -> r.getRebateNum())
                .filter(Objects::nonNull)
                .map(BigDecimal::valueOf)
                .map(this::normalizeRate)
                .findFirst()
                .orElse(BigDecimal.ZERO);
    }

    private BigDecimal getBiMonthRate(LocalDate date, String subAccountId) {
        PoliceEntity p = policeMapper.selectOneByQuery(
                QueryWrapper.create().eq("sub_account_id", subAccountId)
        );
        if (p == null || p.getBiMonthRebate() == null) {
            return BigDecimal.ZERO;
        }

        return p.getBiMonthRebate().stream()
                .filter(r -> !date.isBefore(r.getStartDate())
                        && !date.isAfter(r.getEndDate()))
                .map(r -> r.getRebateNum())
                .filter(Objects::nonNull)
                .map(BigDecimal::valueOf)
                .map(this::normalizeRate)
                .findFirst()
                .orElse(BigDecimal.ZERO);
    }

    /**
     * 是否自运营
     * 规则：
     * 1. virtual_seller_id + platform 匹配
     * 2. date_key 在 operate_time 区间内
     * 3. tag = 自运营
     */
    /**
     * 是否自运营
     * operate_time 格式示例：2025-09-01 至 2025-09-06
     */
    private boolean isSelfOperate(String virtualSellerId,
                                  String platform,
                                  LocalDate dateKey) {

        return xhsDoubleSelfMapper.selectListByQuery(
                QueryWrapper.create()
                        .eq("sub_account_id", virtualSellerId)
                        .eq("platform", platform)
        ).stream().anyMatch(r -> {

            // 1. 必须是自运营
            if (!"自运营".equals(r.getTag())) {
                return false;
            }

            String operateTime = r.getOperateTime();
            if (operateTime == null || operateTime.isBlank()) {
                return false;
            }

            // 2. 解析：2025-09-01 至 2025-09-06
            String[] parts = operateTime.split("至");
            if (parts.length != 2) {
                return false;
            }

            LocalDate start;
            LocalDate end;
            try {
                start = LocalDate.parse(parts[0].trim());
                end = LocalDate.parse(parts[1].trim());
            } catch (Exception ex) {
                // 防御性：脏数据直接忽略
                return false;
            }

            // 3. date_key ∈ [start, end]
            return !dateKey.isBefore(start) && !dateKey.isAfter(end);
        });
    }



    private BigDecimal normalizeRate(BigDecimal r) {
        if (r.compareTo(BigDecimal.ONE) > 0) {
            return r.divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
        }
        return r.setScale(6, RoundingMode.HALF_UP);
    }

    private TuAmountEntity buildBaseTu(TargetDetailEntity c) {
        TuAmountEntity tu = new TuAmountEntity();
        tu.setDateKey(c.getDateKey());
        tu.setBrandCompanyName(c.getBrandCompanyName());
        tu.setVirtualSellerId(c.getVirtualSellerId());
        tu.setPlatform(c.getPlatform());
        tu.setIndustry(c.getIndustry());
        tu.setFirstAdIndustryName(c.getFirstAdIndustryName());
        tu.setSecondAdIndustryName(c.getSecondAdIndustryName());
        tu.setVirtualSellerName(c.getVirtualSellerName());
        return tu;
    }

    enum EventType {
        RECHARGE(1), REFUND(2), CONSUME(3);
        int order;
        EventType(int o) { order = o; }
    }

    @Data
    static class Event {
        EventType type;
        LocalDate date;
        BigDecimal amount;
        TargetDetailEntity consume;
    }

    @AllArgsConstructor
    static class RechargeLot {
        LocalDate rechargeDate;
        BigDecimal remain;
        BigDecimal monthRate;
        BigDecimal biMonthRate;
    }

    @AllArgsConstructor
    @Data
    static class RebatePiece {
        LocalDate rechargeDate;
        BigDecimal amount;
        BigDecimal monthRebateRate;
        BigDecimal biMonthRebateRate;
        BigDecimal monthRebateAmount;
        BigDecimal biMonthRebateAmount;
    }

    @Override
    public Map<String, BigDecimal> getSummary(JSONObject params) {

        // 1️⃣ 兼容 body 包裹
        JSONObject p = params.getJSONObject("body") != null
                ? params.getJSONObject("body")
                : params;

        // 2️⃣ 日期兼容
        Object dateKey = p.get("dateKey");
        if (dateKey instanceof List<?> list && list.size() == 2) {
            p.put("startDate", list.get(0));
            p.put("endDate", list.get(1));
        } else if (dateKey instanceof String s && !s.isBlank()) {
            p.put("startDate", s);
            p.put("endDate", s);
        }

        Map<String, BigDecimal> row = getMapper().summary(p);

        Map<String, BigDecimal> result = new LinkedHashMap<>();
        result.put("cost", row.getOrDefault("cost", BigDecimal.ZERO));
        result.put("rebateAmount", row.getOrDefault("rebateAmount", BigDecimal.ZERO));
        result.put("biMonthRebateAmount", row.getOrDefault("biMonthRebateAmount", BigDecimal.ZERO));
        result.put("totalAmount", row.getOrDefault("totalAmount", BigDecimal.ZERO));
        return result;
    }



}
