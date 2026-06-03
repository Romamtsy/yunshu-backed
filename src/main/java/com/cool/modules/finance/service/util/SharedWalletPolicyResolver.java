package com.cool.modules.finance.service.util;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Set;

@Component
public class SharedWalletPolicyResolver {

    /**
     * 特殊客户：使用 A 档返点
     */
    private static final Set<String> SPECIAL_ROUTE_A_CUSTOMERS = Set.of(
            "北京佳时特装饰工程有限公司",
            "北京巧创空间装饰设计有限公司"
    );

    /**
     * 计算最终生效返点
     */
    public BigDecimal resolveRate(
            String customerName,
            String settlementType,
            String nowRebateA,
            String nowRebateB,
            String nowRebate
    ) {

        BigDecimal rate;

        // 1️⃣ A 档客户
        // 增加更严格的判空保护
        if (customerName != null && SPECIAL_ROUTE_A_CUSTOMERS != null && SPECIAL_ROUTE_A_CUSTOMERS.contains(customerName)) {
            rate = parse(nowRebateA);
        } else {
            rate = parse(nowRebate);
        }

        // 2️⃣ 对私 / 二代扣 2%
        if (settlementType != null &&
                (settlementType.contains("二代") || settlementType.contains("对私"))) {

            rate = rate.subtract(BigDecimal.valueOf(0.02));
            if (rate.compareTo(BigDecimal.ZERO) < 0) {
                rate = BigDecimal.ZERO;
            }
        }

        return rate;
    }

    private BigDecimal parse(String v) {
        if (v == null || v.isBlank()) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(v);
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }
}
