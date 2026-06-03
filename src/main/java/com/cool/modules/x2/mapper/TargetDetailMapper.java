package com.cool.modules.x2.mapper;

import com.cool.modules.x2.vo.EffectiveRetentionVo;
import com.mybatisflex.core.BaseMapper;
import com.cool.modules.x2.entity.TargetDetailEntity;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 小红书x2-品牌公司数据
 */
public interface TargetDetailMapper extends BaseMapper<TargetDetailEntity> {



    @Select("""
        WITH cur AS (
            SELECT
                brand_company_name,
                industry,
                two_month,
                company_cost_all AS current_amount
            FROM xhs_target_detail
            GROUP BY brand_company_name, industry, two_month, company_cost_all
        ),
        pre AS (
            SELECT
                brand_company_name,
                industry,
                two_month,
                company_cost_all AS last_amount
            FROM xhs_target_detail
            WHERE is_effective_company = 1
            GROUP BY brand_company_name, industry, two_month, company_cost_all
        ),
        cf AS (
            SELECT
                brand_company_name,
                industry,
                two_month,
                sum(jj_cash_amount) AS current_amount
            FROM xhs_target_detail
            WHERE platform = '聚光'
            GROUP BY brand_company_name, industry, two_month
        ),
        cf_pre AS (
            SELECT
                brand_company_name,
                industry,
                two_month,
                sum(jj_cash_amount) AS lastJuGuangAmount
            FROM xhs_target_detail
            WHERE platform = '聚光'
            GROUP BY brand_company_name, industry, two_month
        )
        SELECT
            cur.brand_company_name        AS brandCompanyName,
            cur.two_month                 AS currentTwoMonth,
            cur.current_amount            AS currentAmount,
            cf.current_amount             AS currentJuGuangAmount,
            pre.two_month                 AS lastTwoMonth,
            pre.last_amount               AS lastAmount,
            cf_pre.lastJuGuangAmount      AS lastJuGuangAmount,
            cur.industry                  AS industry,
            CASE
                WHEN cur.current_amount >= 180000
                 AND pre.last_amount >= 180000
                THEN '满足'
                ELSE '不满足'
            END AS isRetained
        FROM cur
        LEFT JOIN pre
            ON pre.brand_company_name = cur.brand_company_name
           AND pre.industry = cur.industry
           AND pre.two_month = (
                SELECT
                    CONCAT(
                        YEAR(
                            DATE_SUB(
                                STR_TO_DATE(
                                    CONCAT(
                                        SUBSTRING_INDEX(cur.two_month, '年', 1),
                                        '-',
                                        SUBSTRING_INDEX(
                                            SUBSTRING_INDEX(cur.two_month, '年', -1),
                                            '月', 1
                                        ),
                                        '-01'
                                    ),
                                    '%Y-%m-%d'
                                ),
                                INTERVAL 2 MONTH
                            )
                        ),
                        '年',
                        MONTH(
                            DATE_SUB(
                                STR_TO_DATE(
                                    CONCAT(
                                        SUBSTRING_INDEX(cur.two_month, '年', 1),
                                        '-',
                                        SUBSTRING_INDEX(
                                            SUBSTRING_INDEX(cur.two_month, '年', -1),
                                            '月', 1
                                        ),
                                        '-01'
                                    ),
                                    '%Y-%m-%d'
                                ),
                                INTERVAL 2 MONTH
                            )
                        ),
                        '月-',
                        MONTH(
                            DATE_SUB(
                                STR_TO_DATE(
                                    CONCAT(
                                        SUBSTRING_INDEX(cur.two_month, '年', 1),
                                        '-',
                                        SUBSTRING_INDEX(
                                            SUBSTRING_INDEX(cur.two_month, '年', -1),
                                            '月', 1
                                        ),
                                        '-01'
                                    ),
                                    '%Y-%m-%d'
                                ),
                                INTERVAL 1 MONTH
                            )
                        ),
                        '月'
                    )
                )
        LEFT JOIN cf
    		    ON cur.brand_company_name = cf.brand_company_name
            AND cur.industry = cf.industry
    	    AND cur.two_month = cf.two_month
        LEFT JOIN cf_pre
    		    ON cur.brand_company_name = cf_pre.brand_company_name
            AND cur.industry = cf_pre.industry
    	    AND pre.two_month = cf_pre.two_month
        WHERE 
            pre.last_amount IS NOT NULL
            AND cur.current_amount IS NOT NULL
        ORDER BY pre.two_month desc
    """)
    List<EffectiveRetentionVo> queryRetention();
}
