package com.cool.modules.finance.mapper;

import com.mybatisflex.core.BaseMapper;
import com.cool.modules.finance.entity.SharedWalletEntity;
import com.mybatisflex.core.paginate.Page;
import io.lettuce.core.dynamic.annotation.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 财务-共享钱包
 */
public interface SharedWalletMapper extends BaseMapper<SharedWalletEntity> {


    @Select("""
    SELECT
        sw.date_key AS dateKey,
        MONTH(sw.date_key) AS month,

        CASE
            WHEN sw.payment_type = '加款' THEN sw.receiving_account
            ELSE sw.account_name
        END AS accountName,

        CASE
            WHEN sw.payment_type = '加款' THEN sw.receiving_account_id
            ELSE sw.account_id
        END AS accountId,

        CASE
            WHEN sw.payment_type = '退款' THEN sw.advertiser_name
            ELSE sw.payee_customer_name
        END AS customerName,

        sw.platform AS platform,

        SUM(sw.recharge) AS recharge,

        SUM(CASE WHEN sw.payment_type = '加款' THEN sw.recharge ELSE 0 END)
            AS electronicRecharge,

        SUM(CASE WHEN sw.payment_type = '退款' THEN sw.recharge ELSE 0 END)
            AS electronicRefund,

        SUM(CASE WHEN sw.payment_type = '加款' THEN sw.recharge ELSE 0 END)
        - SUM(CASE WHEN sw.payment_type = '退款' THEN sw.recharge ELSE 0 END)
            AS actualRecharge,

        pol.payMethods   AS payType,
        pol.nowRebateA   AS nowRebateA,
        pol.nowRebateB   AS nowRebateB,
        pol.nowRebate    AS nowRebate,
        pol.groupName    AS groupName,
        pol.businessman  AS businessman,

        pg.pay_company   AS payCompany,
        SUM(fr.amount)   AS payAmount

    FROM fin_share_wallet sw

    /* ========== 政策表：同客户多条时，选"月份最多"的那条 ========== */
    LEFT JOIN (
        SELECT
            advertiserName,
            businessman,
            payMethods,
            groupName,
            nowRebateA,
            nowRebateB,
            nowRebate
        FROM (
            SELECT
                JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.advertiser_name')) AS advertiserName,
                JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.businessman'))     AS businessman,
                JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.pay_methods'))     AS payMethods,
                JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.abbreviation'))    AS groupName,
                p.now_rebate_a                                                   AS nowRebateA,
                p.now_rebate_b                                                   AS nowRebateB,
                p.now_rebate                                                     AS nowRebate,
                JSON_LENGTH(p.now_rebate)                                        AS rebateSize,
                ROW_NUMBER() OVER (
                    PARTITION BY JSON_UNQUOTE(JSON_EXTRACT(meta.attributes,'$.advertiser_name'))
                    ORDER BY JSON_LENGTH(p.now_rebate) DESC
                ) AS rn
            FROM policy p
            LEFT JOIN metadata_info meta
                ON p.advertiser_id = meta.id
            WHERE p.account_type = #{accountTypeCn}
        ) t
        WHERE rn = 1
    ) pol
        ON pol.advertiserName =
           CASE
               WHEN sw.payment_type = '退款' THEN sw.advertiser_name
               ELSE sw.payee_customer_name
           END

    /* ========== 集团 → 打款公司 ========== */
    LEFT JOIN fin_pay_group pg
        ON pg.platform   = sw.platform
       AND pg.group_name = pol.groupName

    /* ========== 银行流水（月度） ========== */
    LEFT JOIN fin_record fr
        ON fr.payee_account_name = pg.pay_company
       AND fr.classify           = sw.platform
       AND fr.record_status      = '已确认'
       AND DATE_FORMAT(fr.trade_time,'%Y-%m')
           = DATE_FORMAT(sw.date_key,'%Y-%m')

    WHERE sw.platform = #{platform}
      AND sw.date_key BETWEEN #{startDate} AND #{endDate}

    GROUP BY
        sw.date_key,
        month,
        accountName,
        accountId,
        customerName,
        sw.platform,
        pol.payMethods,
        pol.nowRebateA,
        pol.nowRebateB,
        pol.nowRebate,
        pol.groupName,
        pol.businessman,
        pg.pay_company

    ORDER BY sw.date_key DESC
    """)
    List<Map<String, Object>> selectSharedWalletLedger(
            @Param("platform") String platform,
            @Param("accountTypeCn") String accountTypeCn,
            @Param("startDate") String startDate,
            @Param("endDate") String endDate
    );

    @Select("""
<script>
SELECT
    /* ===== 时间 ===== */
    sw.date_key                                       AS dateKey,
    DATE_FORMAT(sw.date_key, '%Y-%m')                 AS yMonth,

    /* ===== 账户 / 客户 ===== */
    CASE
        WHEN sw.payment_type = '加款'
            THEN sw.receiving_account
        ELSE sw.account_name
    END                                               AS accountName,

    CASE
        WHEN sw.payment_type = '退款'
            THEN sw.advertiser_name
        ELSE sw.payee_customer_name
    END                                               AS customerName,

    sw.platform                                       AS platform,

    /* ===== 充值金额 ===== */
    SUM(sw.recharge)                                  AS totalRecharge,

    SUM(
        CASE WHEN sw.payment_type = '加款'
            THEN sw.recharge ELSE 0 END
    )                                                  AS electronicRecharge,

    SUM(
        CASE WHEN sw.payment_type = '退款'
            THEN sw.recharge ELSE 0 END
    )                                                  AS electronicRefund,

    SUM(
        CASE WHEN sw.payment_type = '加款'
            THEN sw.recharge ELSE 0 END
    )
    -
    SUM(
        CASE WHEN sw.payment_type = '退款'
            THEN sw.recharge ELSE 0 END
    )                                                  AS actualRecharge,

    /* ===== 政策 / 组织 ===== */
    pol.payMethods                                    AS settlementType,
    pol.groupName                                     AS groupName,
    pol.businessman                                   AS businessUser,
    pol.nowRebateA,
    pol.nowRebateB,
    pol.nowRebate,

    /* ===== 当天集团打款（日汇总） ===== */
    IFNULL(pay.payAmount, 0)                          AS payAmount

FROM fin_share_wallet sw

/* ========= 政策表：同客户同平台只保留"数据最多"的一条 ========= */
LEFT JOIN (
    SELECT *
    FROM (
        SELECT
            JSON_UNQUOTE(JSON_EXTRACT(m.attributes,'$.advertiser_name')) AS advertiserName,
            JSON_UNQUOTE(JSON_EXTRACT(m.attributes,'$.businessman'))     AS businessman,
            JSON_UNQUOTE(JSON_EXTRACT(m.attributes,'$.pay_methods'))     AS payMethods,
            JSON_UNQUOTE(JSON_EXTRACT(m.attributes,'$.abbreviation'))    AS groupName,
            p.account_type                                               AS accountType,
            p.now_rebate_a                                               AS nowRebateA,
            p.now_rebate_b                                               AS nowRebateB,
            p.now_rebate                                                 AS nowRebate,
            ROW_NUMBER() OVER (
                PARTITION BY
                    JSON_UNQUOTE(JSON_EXTRACT(m.attributes,'$.advertiser_name')),
                    p.account_type
                ORDER BY JSON_LENGTH(p.now_rebate) DESC
            ) AS rn
        FROM policy p
        LEFT JOIN metadata_info m
            ON p.advertiser_id = m.id
        <if test="accountTypeCn != null and accountTypeCn != ''">
        WHERE p.account_type = #{accountTypeCn}
        </if>
    ) t
    WHERE rn = 1
) pol
ON pol.advertiserName =
   CASE
       WHEN sw.payment_type = '退款'
           THEN sw.advertiser_name
       ELSE sw.payee_customer_name
   END

/* ========= 集团打款（日汇总） ========= */
LEFT JOIN (
    SELECT
        pg.group_name,
        DATE(fr.trade_time)       AS tradeDate,
        SUM(fr.amount)            AS payAmount
    FROM fin_pay_group pg
    JOIN fin_record fr
        ON fr.payee_account_name = pg.pay_company
    <if test="platformCn != null and platformCn != ''">
    WHERE pg.platform = #{platformCn}
    </if>
    GROUP BY
        pg.group_name,
        DATE(fr.trade_time)
) pay
ON  pay.group_name = pol.groupName
AND pay.tradeDate = DATE(sw.date_key)

WHERE 1 = 1
AND sw.recharge != 0

<if test="platformFilter != null and platformFilter.size() > 0">
    AND sw.platform IN
    <foreach item="pf" collection="platformFilter" open="(" separator="," close=")">
        #{pf}
    </foreach>
</if>

<if test="startDate != null and startDate != ''">
    AND sw.date_key <![CDATA[>=]]> #{startDate}
</if>

<if test="endDate != null and endDate != ''">
    AND sw.date_key <![CDATA[<=]]> #{endDate}
</if>

<if test="customerName != null and customerName != ''">
    AND (
        CASE
            WHEN sw.payment_type = '退款'
                THEN sw.advertiser_name
            ELSE sw.payee_customer_name
        END
    ) LIKE CONCAT('%', #{customerName}, '%')
</if>

<if test="groupName != null and groupName != ''">
    AND pol.groupName LIKE CONCAT('%', #{groupName}, '%')
</if>

GROUP BY
    sw.date_key,
    yMonth,
    accountName,
    customerName,
    sw.platform,
    pol.payMethods,
    pol.groupName,
    pol.businessman,
    pol.nowRebateA,
    pol.nowRebateB,
    pol.nowRebate,
    pay.payAmount

ORDER BY sw.date_key DESC
LIMIT #{limit} OFFSET #{offset}
</script>
""")
    List<Map<String, Object>> selectSharedWalletLedgerList(
            @Param("platformFilter") List<String> platformFilter,
            @Param("accountTypeCn") String accountTypeCn,
            @Param("platformCn") String platformCn,
            @Param("customerName") String customerName,
            @Param("groupName") String groupName,
            @Param("startDate") String startDate,
            @Param("endDate") String endDate,
            @Param("offset") long offset,
            @Param("limit") long limit
    );


    @Select("""
<script>
SELECT COUNT(1)
FROM (
    SELECT
        sw.date_key,

        CASE
            WHEN sw.payment_type = '加款' THEN sw.receiving_account
            ELSE sw.account_name
        END AS accountName,

        CASE
            WHEN sw.payment_type = '退款' THEN sw.advertiser_name
            ELSE sw.payee_customer_name
        END AS customerName,

        pol.groupName

    FROM fin_share_wallet sw

    /* ========= 政策表：同客户同平台只保留"数据最多"的一条 ========= */
    LEFT JOIN (
        SELECT *
        FROM (
            SELECT
                JSON_UNQUOTE(JSON_EXTRACT(m.attributes,'$.advertiser_name')) AS advertiserName,
                JSON_UNQUOTE(JSON_EXTRACT(m.attributes,'$.abbreviation'))    AS groupName,
                p.account_type                                               AS accountType,
                ROW_NUMBER() OVER (
                    PARTITION BY
                        JSON_UNQUOTE(JSON_EXTRACT(m.attributes,'$.advertiser_name')),
                        p.account_type
                    ORDER BY JSON_LENGTH(p.now_rebate) DESC
                ) AS rn
            FROM policy p
            LEFT JOIN metadata_info m
                ON p.advertiser_id = m.id
            <if test="accountTypeCn != null and accountTypeCn != ''">
            WHERE p.account_type = #{accountTypeCn}
            </if>
        ) t
        WHERE rn = 1
    ) pol
    ON pol.advertiserName =
       CASE
           WHEN sw.payment_type = '退款' THEN sw.advertiser_name
           ELSE sw.payee_customer_name
       END

    /* ========= 条件 ========= */
    WHERE 1 = 1
    AND sw.recharge != 0

    <if test="platformFilter != null and platformFilter.size() > 0">
        AND sw.platform IN
        <foreach item="pf" collection="platformFilter" open="(" separator="," close=")">
            #{pf}
        </foreach>
    </if>

    AND sw.date_key BETWEEN #{startDate} AND #{endDate}

    <if test="customerName != null and customerName != ''">
        AND (
            CASE
                WHEN sw.payment_type = '退款' THEN sw.advertiser_name
                ELSE sw.payee_customer_name
            END
        ) LIKE CONCAT('%', #{customerName}, '%')
    </if>

    <if test="groupName != null and groupName != ''">
        AND pol.groupName LIKE CONCAT('%', #{groupName}, '%')
    </if>

    GROUP BY
        sw.date_key,
        accountName,
        customerName,
        pol.groupName
) t
</script>
""")
    long countSharedWalletLedgerList(
            @Param("platformFilter") List<String> platformFilter,
            @Param("accountTypeCn") String accountTypeCn,
            @Param("customerName") String customerName,
            @Param("groupName") String groupName,
            @Param("startDate") String startDate,
            @Param("endDate") String endDate
    );

}
