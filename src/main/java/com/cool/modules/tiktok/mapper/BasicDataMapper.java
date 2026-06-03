package com.cool.modules.tiktok.mapper;

import com.cool.modules.tiktok.entity.BasicDataEntity;
import com.mybatisflex.core.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Map;

@Mapper
public interface BasicDataMapper extends BaseMapper<BasicDataEntity> {

    @Select("""
<script>
SELECT
    COALESCE(SUM(cost), 0)                  AS cost,
    COALESCE(SUM(estimated_rebate), 0)      AS estimatedRebate,
    COALESCE(SUM(actual_rebate_amount), 0) AS actualRebateAmount,
    COALESCE(SUM(estimated_profit), 0)     AS estimatedProfit
FROM tiktok_base_data
<where>

    <if test="params.customerName != null and params.customerName != ''">
        AND customer_name LIKE CONCAT('%', #{params.customerName}, '%')
    </if>

    <if test="params.accountName != null and params.accountName != ''">
        AND account_name LIKE CONCAT('%', #{params.accountName}, '%')
    </if>

    <if test="params.firstClass != null and params.firstClass != ''">
        AND first_class LIKE CONCAT('%', #{params.firstClass}, '%')
    </if>

    <if test="params.secondClass != null and params.secondClass != ''">
        AND second_class LIKE CONCAT('%', #{params.secondClass}, '%')
    </if>

    <if test="params.tag != null and params.tag != ''">
        AND tag LIKE CONCAT('%', #{params.tag}, '%')
    </if>

    <if test="params.companyBelong != null and params.companyBelong != ''">
        AND company_belong = #{params.companyBelong}
    </if>

    <if test="params.accountType != null and params.accountType != ''">
        AND account_type = #{params.accountType}
    </if>

    <if test="params.biddingCategory != null and params.biddingCategory != ''">
        AND bidding_category = #{params.biddingCategory}
    </if>

    <if test="params.accountId != null and params.accountId != ''">
        AND account_id = #{params.accountId}
    </if>

    <if test="params.parentId != null and params.parentId != ''">
        AND parent_id = #{params.parentId}
    </if>

    <if test="params.advertiserId != null and params.advertiserId != ''">
        AND advertiser_id = #{params.advertiserId}
    </if>

    <if test="params.year != null">
        AND year = #{params.year}
    </if>

    <if test="params.month != null">
        AND month = #{params.month}
    </if>

    <if test="params.quarter != null">
        AND quarter = #{params.quarter}
    </if>

    <if test="params.weekOfYear != null">
        AND week_of_year = #{params.weekOfYear}
    </if>

    <if test="params.startDate != null">
        AND report_date <![CDATA[>=]]> #{params.startDate}
    </if>

    <if test="params.endDate != null">
        AND report_date <![CDATA[<=]]> #{params.endDate}
    </if>

    <if test="params.cost != null">
        AND cost <![CDATA[>=]]> #{params.cost}
    </if>

    <if test="params.policyRate != null">
        AND policy_rate <![CDATA[>=]]> #{params.policyRate}
    </if>

    <if test="params.estimatedRebate != null">
        AND estimated_rebate <![CDATA[>=]]> #{params.estimatedRebate}
    </if>

    <if test="params.actualRebateRate != null">
        AND actual_rebate_rate <![CDATA[>=]]> #{params.actualRebateRate}
    </if>

    <if test="params.actualRebateAmount != null">
        AND actual_rebate_amount <![CDATA[>=]]> #{params.actualRebateAmount}
    </if>

    <if test="params.estimatedProfit != null">
        AND estimated_profit <![CDATA[>=]]> #{params.estimatedProfit}
    </if>

</where>
</script>
""")
    Map<String, Object> summary(@Param("params") Map<String, Object> params);

}