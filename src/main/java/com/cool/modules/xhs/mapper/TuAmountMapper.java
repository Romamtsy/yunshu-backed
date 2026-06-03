package com.cool.modules.xhs.mapper;

import com.mybatisflex.core.BaseMapper;
import com.cool.modules.xhs.entity.TuAmountEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 小红书-真实吐点
 */
@Mapper
public interface TuAmountMapper extends BaseMapper<TuAmountEntity> {
    @Select("""
<script>
SELECT
    IFNULL(SUM(cost),0)                    AS cost,
    IFNULL(SUM(rebate_amount),0)           AS rebateAmount,
    IFNULL(SUM(bi_month_rebate_amount),0)  AS biMonthRebateAmount,
    IFNULL(SUM(total_amount),0)            AS totalAmount
FROM xhs_tu_amount
<where>

<!-- ========== 日期智能匹配 ========== -->
<if test="dateKey != null and dateKey != ''">
    <choose>
        <!-- 年份：2025 -->
        <when test="dateKey.length() == 4">
            AND date_key BETWEEN CONCAT(#{dateKey},'-01-01')
                             AND CONCAT(#{dateKey},'-12-31')
        </when>

        <!-- 年月：2025-03 -->
        <when test="dateKey.length() == 7">
            AND date_key BETWEEN CONCAT(#{dateKey},'-01')
                             AND LAST_DAY(CONCAT(#{dateKey},'-01'))
        </when>

        <!-- 完整日期：2025-03-01 -->
        <otherwise>
            AND date_key = #{dateKey}
        </otherwise>
    </choose>
</if>

    <if test="platform != null and platform != ''">
        AND platform = #{platform}
    </if>

    <if test="virtualSellerId != null and virtualSellerId != ''">
        AND virtual_seller_id = #{virtualSellerId}
    </if>

    <!-- ========== 模糊匹配 ========== -->
    <if test="brandCompanyName != null and brandCompanyName != ''">
        AND brand_company_name LIKE CONCAT('%', #{brandCompanyName}, '%')
    </if>

    <if test="virtualSellerName != null and virtualSellerName != ''">
        AND virtual_seller_name LIKE CONCAT('%', #{virtualSellerName}, '%')
    </if>

    <if test="industry != null and industry != ''">
        AND industry LIKE CONCAT('%', #{industry}, '%')
    </if>

    <!-- ========== 数值区间 ========== -->
    <if test="costMin != null">
        AND cost &gt;= #{costMin}
    </if>
    <if test="costMax != null">
        AND cost &lt;= #{costMax}
    </if>

    <if test="rebateAmountMin != null">
        AND rebate_amount &gt;= #{rebateAmountMin}
    </if>
    <if test="rebateAmountMax != null">
        AND rebate_amount &lt;= #{rebateAmountMax}
    </if>

    <if test="biMonthRebateAmountMin != null">
        AND bi_month_rebate_amount &gt;= #{biMonthRebateAmountMin}
    </if>
    <if test="biMonthRebateAmountMax != null">
        AND bi_month_rebate_amount &lt;= #{biMonthRebateAmountMax}
    </if>

    <if test="totalAmountMin != null">
        AND total_amount &gt;= #{totalAmountMin}
    </if>
    <if test="totalAmountMax != null">
        AND total_amount &lt;= #{totalAmountMax}
    </if>

</where>
</script>
""")
    Map<String, BigDecimal> summary(Map<String, Object> params);

}
