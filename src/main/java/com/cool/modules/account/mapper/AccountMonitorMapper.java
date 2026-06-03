package com.cool.modules.account.mapper;

import com.cool.modules.account.dto.AccountUseStatDto;
import com.cool.modules.account.entity.AccountMonitorEntity;
import com.mybatisflex.core.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * Customer account monitor statistics.
 */
public interface AccountMonitorMapper extends BaseMapper<AccountMonitorEntity> {

    String SOURCE_SWITCH_MONTH = "2026-04";

    String TARGET_TAGS = """
            target_tags AS (
                SELECT 'LOCAL' AS acc_type, '\u81ea\u8fd0\u8425' AS tag
                UNION ALL SELECT 'LOCAL', '\u8d70\u91cf'
                UNION ALL SELECT 'LOCAL', '\u6536\u91cf'
                UNION ALL SELECT 'AD', '\u975e\u6536\u91cf'
                UNION ALL SELECT 'AD', '\u6536\u91cf'
                UNION ALL SELECT 'QIANCHUAN', '\u975e\u6536\u91cf'
                UNION ALL SELECT 'QIANCHUAN', '\u6536\u91cf'
            )
            """;

    String ARK_ACCOUNT_TYPE_CASE = """
            CASE
                WHEN ark.account_type = 'AD' THEN 'AD'
                WHEN UPPER(ark.account_type) = 'QIANCHUAN' OR ark.account_type = '\u5343\u5ddd' THEN 'QIANCHUAN'
                WHEN UPPER(ark.account_type) = 'LOCAL' OR ark.account_type = '\u672c\u5730\u63a8' THEN 'LOCAL'
                ELSE ark.account_type
            END
            """;

    String ARK_ACCOUNT_TYPE_EXPR = " (" + ARK_ACCOUNT_TYPE_CASE + ") ";

    String ARK_PRE_TAG_EXPR = """
             COALESCE(
                NULLIF(NULLIF(TRIM(ark.system_tag), ''), '--'),
                NULLIF(NULLIF(TRIM(ark.report_tag), ''), '--'),
                NULLIF(NULLIF(TRIM(ark.comprehensive_report_tag), ''), '--')
            ) 
            """;

    String ARK_POST_TAG_EXPR = """
             COALESCE(
                NULLIF(NULLIF(TRIM(ark.pre_settlement_tag), ''), '--'),
                NULLIF(NULLIF(TRIM(ark.comprehensive_report_tag), ''), '--'),
                NULLIF(NULLIF(TRIM(ark.report_tag), ''), '--')
            ) 
            """;

    String LEGACY_COMPANY_CASE = """
            CASE
                WHEN JSON_EXTRACT(meta.attributes, '$.company_belong') IS NOT NULL
                     AND JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.company_belong')) != ''
                    THEN JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.company_belong'))
                WHEN qw1.advertiser_id IS NOT NULL THEN '\u8da3\u4e3a'
                WHEN qw2.advertiser_name IS NOT NULL THEN '\u8da3\u4e3a'
                ELSE '\u597d\u73a9'
            END
            """;

    String ARK_COMPANY_CASE = """
            CASE
                WHEN qw1.advertiser_id IS NOT NULL THEN '\u8da3\u4e3a'
                WHEN qw2.advertiser_name IS NOT NULL THEN '\u8da3\u4e3a'
                ELSE '\u597d\u73a9'
            END
            """;

    String LEGACY_BASE_FOR_MONTH = """
            legacy_date_ranges AS (
                SELECT
                    account_id,
                    DATE_FORMAT(get_date, '%Y-%m') AS y_month,
                    MAX(get_date) AS latest_date
                FROM account_monitor
                WHERE DATE_FORMAT(get_date, '%Y-%m') = #{yMonth}
                  AND DATE_FORMAT(get_date, '%Y-%m') &lt; '2026-04'
                GROUP BY account_id, DATE_FORMAT(get_date, '%Y-%m')
            ),
            legacy_base AS (
                SELECT
                    meta.data_type AS accountType,
                    dr.y_month,
                    CASE
                        WHEN meta.data_type IN ('AD', 'QIANCHUAN') AND am.month_first_show_tag IN ('\u81ea\u8fd0\u8425', '\u8d70\u91cf') THEN '\u975e\u6536\u91cf'
                        ELSE am.month_first_show_tag
                    END AS pre_tag,
                    CASE
                        WHEN meta.data_type IN ('AD', 'QIANCHUAN') AND am.show_tag IN ('\u81ea\u8fd0\u8425', '\u8d70\u91cf') THEN '\u975e\u6536\u91cf'
                        ELSE am.show_tag
                    END AS post_tag,
                    COALESCE(am.month_bidding_cost, 0) AS cost,
                    CAST(am.account_id AS CHAR) AS account_id,
                    """ + LEGACY_COMPANY_CASE + """
                     AS company_belong
                FROM account_monitor am
                JOIN metadata_info meta ON am.account_id = meta.id
                LEFT JOIN qw_wei_policy qw1 ON meta.parent_id = qw1.advertiser_id
                LEFT JOIN qw_wei_policy qw2 ON JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.advertiser_name')) = qw2.advertiser_name
                JOIN legacy_date_ranges dr ON am.account_id = dr.account_id AND am.get_date = dr.latest_date
                WHERE meta.data_type IS NOT NULL
                  AND (am.month_first_show_tag IS NOT NULL OR am.show_tag IS NOT NULL)
                  <if test="companyBelong != null and companyBelong != ''">
                    AND """ + LEGACY_COMPANY_CASE + """
                     = #{companyBelong}
                  </if>
            )
            """;

    String ARK_BASE_FOR_MONTH = """
            ark_base AS (
                SELECT
                    """ + ARK_ACCOUNT_TYPE_EXPR + """
                     AS accountType,
                    DATE_FORMAT(STR_TO_DATE(ark.p_date, '%Y-%m-%d'), '%Y-%m') AS y_month,
                    CASE
                        WHEN """ + ARK_ACCOUNT_TYPE_EXPR + """
                         IN ('AD', 'QIANCHUAN') AND """ + ARK_PRE_TAG_EXPR + """
                         IN ('\u81ea\u8fd0\u8425', '\u8d70\u91cf') THEN '\u975e\u6536\u91cf'
                        ELSE """ + ARK_PRE_TAG_EXPR + """
                    END AS pre_tag,
                    CASE
                        WHEN """ + ARK_ACCOUNT_TYPE_EXPR + """
                         IN ('AD', 'QIANCHUAN') AND """ + ARK_POST_TAG_EXPR + """
                         IN ('\u81ea\u8fd0\u8425', '\u8d70\u91cf') THEN '\u975e\u6536\u91cf'
                        ELSE """ + ARK_POST_TAG_EXPR + """
                    END AS post_tag,
                    COALESCE(ark.total_cost, 0) AS cost,
                    ark.advertiser_id AS account_id,
                    """ + ARK_COMPANY_CASE + """
                     AS company_belong
                FROM tiktok_ark_cost_detail ark
                LEFT JOIN qw_wei_policy qw1 ON CAST(ark.advertiser_id AS UNSIGNED) = qw1.advertiser_id
                LEFT JOIN qw_wei_policy qw2 ON ark.customer_name = qw2.advertiser_name AND ark.account_type = qw2.account_type
                WHERE STR_TO_DATE(ark.p_date, '%Y-%m-%d') IS NOT NULL
                  AND DATE_FORMAT(STR_TO_DATE(ark.p_date, '%Y-%m-%d'), '%Y-%m') = #{yMonth}
                  AND DATE_FORMAT(STR_TO_DATE(ark.p_date, '%Y-%m-%d'), '%Y-%m') &gt;= '2026-04'
                  AND ark.account_type IS NOT NULL
                  AND (ark.system_tag IS NOT NULL OR ark.pre_settlement_tag IS NOT NULL)
                  <if test="companyBelong != null and companyBelong != ''">
                    AND """ + ARK_COMPANY_CASE + """
                     = #{companyBelong}
                  </if>
            )
            """;

    String LEGACY_BASE_FOR_RANGE = """
            legacy_date_ranges AS (
                SELECT
                    account_id,
                    DATE_FORMAT(get_date, '%Y-%m') AS y_month,
                    YEAR(get_date) AS y_year,
                    MAX(get_date) AS latest_date
                FROM account_monitor
                WHERE DATE_FORMAT(get_date, '%Y-%m') &gt;= #{startTime}
                  AND DATE_FORMAT(get_date, '%Y-%m') &lt;= #{endTime}
                  AND DATE_FORMAT(get_date, '%Y-%m') &lt; '2026-04'
                GROUP BY account_id, DATE_FORMAT(get_date, '%Y-%m'), YEAR(get_date)
            ),
            legacy_base AS (
                SELECT
                    meta.data_type AS accountType,
                    dr.y_month,
                    dr.y_year,
                    CASE
                        WHEN meta.data_type IN ('AD', 'QIANCHUAN') AND am.month_first_show_tag IN ('\u81ea\u8fd0\u8425', '\u8d70\u91cf') THEN '\u975e\u6536\u91cf'
                        ELSE am.month_first_show_tag
                    END AS pre_tag,
                    CASE
                        WHEN meta.data_type IN ('AD', 'QIANCHUAN') AND am.show_tag IN ('\u81ea\u8fd0\u8425', '\u8d70\u91cf') THEN '\u975e\u6536\u91cf'
                        ELSE am.show_tag
                    END AS post_tag,
                    COALESCE(am.month_bidding_cost, 0) AS cost,
                    CAST(am.account_id AS CHAR) AS account_id,
                    """ + LEGACY_COMPANY_CASE + """
                     AS company_belong
                FROM account_monitor am
                JOIN metadata_info meta ON am.account_id = meta.id
                LEFT JOIN qw_wei_policy qw1 ON meta.parent_id = qw1.advertiser_id
                LEFT JOIN qw_wei_policy qw2 ON JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.advertiser_name')) = qw2.advertiser_name
                JOIN legacy_date_ranges dr ON am.account_id = dr.account_id AND am.get_date = dr.latest_date
                WHERE meta.data_type IS NOT NULL
                  AND (am.month_first_show_tag IS NOT NULL OR am.show_tag IS NOT NULL)
                  <if test="companyBelong != null and companyBelong != ''">
                    AND """ + LEGACY_COMPANY_CASE + """
                     = #{companyBelong}
                  </if>
            )
            """;

    String ARK_BASE_FOR_RANGE = """
            ark_base AS (
                SELECT
                    """ + ARK_ACCOUNT_TYPE_EXPR + """
                     AS accountType,
                    DATE_FORMAT(STR_TO_DATE(ark.p_date, '%Y-%m-%d'), '%Y-%m') AS y_month,
                    YEAR(STR_TO_DATE(ark.p_date, '%Y-%m-%d')) AS y_year,
                    CASE
                        WHEN """ + ARK_ACCOUNT_TYPE_EXPR + """
                         IN ('AD', 'QIANCHUAN') AND """ + ARK_PRE_TAG_EXPR + """
                         IN ('\u81ea\u8fd0\u8425', '\u8d70\u91cf') THEN '\u975e\u6536\u91cf'
                        ELSE """ + ARK_PRE_TAG_EXPR + """
                    END AS pre_tag,
                    CASE
                        WHEN """ + ARK_ACCOUNT_TYPE_EXPR + """
                         IN ('AD', 'QIANCHUAN') AND """ + ARK_POST_TAG_EXPR + """
                         IN ('\u81ea\u8fd0\u8425', '\u8d70\u91cf') THEN '\u975e\u6536\u91cf'
                        ELSE """ + ARK_POST_TAG_EXPR + """
                    END AS post_tag,
                    COALESCE(ark.total_cost, 0) AS cost,
                    ark.advertiser_id AS account_id,
                    """ + ARK_COMPANY_CASE + """
                     AS company_belong
                FROM tiktok_ark_cost_detail ark
                LEFT JOIN qw_wei_policy qw1 ON CAST(ark.advertiser_id AS UNSIGNED) = qw1.advertiser_id
                LEFT JOIN qw_wei_policy qw2 ON ark.customer_name = qw2.advertiser_name AND ark.account_type = qw2.account_type
                WHERE STR_TO_DATE(ark.p_date, '%Y-%m-%d') IS NOT NULL
                  AND DATE_FORMAT(STR_TO_DATE(ark.p_date, '%Y-%m-%d'), '%Y-%m') &gt;= #{startTime}
                  AND DATE_FORMAT(STR_TO_DATE(ark.p_date, '%Y-%m-%d'), '%Y-%m') &lt;= #{endTime}
                  AND DATE_FORMAT(STR_TO_DATE(ark.p_date, '%Y-%m-%d'), '%Y-%m') &gt;= '2026-04'
                  AND ark.account_type IS NOT NULL
                  AND (ark.system_tag IS NOT NULL OR ark.pre_settlement_tag IS NOT NULL)
                  <if test="companyBelong != null and companyBelong != ''">
                    AND """ + ARK_COMPANY_CASE + """
                     = #{companyBelong}
                  </if>
            )
            """;

    String BASE_DATA_FROM_MONTH = """
            base_data AS (
                SELECT accountType, y_month, pre_tag, post_tag, cost, account_id, company_belong FROM legacy_base
                UNION ALL
                SELECT accountType, y_month, pre_tag, post_tag, cost, account_id, company_belong FROM ark_base
            )
            """;

    String BASE_DATA_FROM_RANGE = """
            base_data AS (
                SELECT accountType, y_month, y_year, pre_tag, post_tag, cost, account_id, company_belong FROM legacy_base
                UNION ALL
                SELECT accountType, y_month, y_year, pre_tag, post_tag, cost, account_id, company_belong FROM ark_base
            )
            """;

    @Select({
            "<script>",
            "WITH ",
            TARGET_TAGS, ",",
            LEGACY_BASE_FOR_MONTH, ",",
            ARK_BASE_FOR_MONTH, ",",
            BASE_DATA_FROM_MONTH,
            "SELECT t.acc_type AS accountType, #{yMonth} AS yMonth, t.tag AS tagType, '\u7533\u8bc9\u524d' AS tagCategory,",
            "       COALESCE(SUM(CASE WHEN b.pre_tag = t.tag THEN b.cost ELSE 0 END), 0) AS totalMonthlyCost,",
            "       COUNT(DISTINCT CASE WHEN b.pre_tag = t.tag THEN b.account_id END) AS accountCount",
            "FROM target_tags t",
            "LEFT JOIN base_data b ON b.accountType = t.acc_type",
            "GROUP BY t.acc_type, t.tag",
            "UNION ALL",
            "SELECT t.acc_type AS accountType, #{yMonth} AS yMonth, t.tag AS tagType, '\u7533\u8bc9\u540e' AS tagCategory,",
            "       COALESCE(SUM(CASE WHEN b.post_tag = t.tag THEN b.cost ELSE 0 END), 0) AS totalMonthlyCost,",
            "       COUNT(DISTINCT CASE WHEN b.post_tag = t.tag THEN b.account_id END) AS accountCount",
            "FROM target_tags t",
            "LEFT JOIN base_data b ON b.accountType = t.acc_type",
            "GROUP BY t.acc_type, t.tag",
            "ORDER BY yMonth, accountType, tagCategory, tagType",
            "</script>"
    })
    List<AccountUseStatDto> monthTagCompareList(@Param("yMonth") String yMonth, @Param("companyBelong") String companyBelong);

    @Select({
            "<script>",
            "WITH params AS (SELECT CONCAT(#{yYear}, '-01') AS start_month, CONCAT(#{yYear}, '-12') AS end_month),",
            TARGET_TAGS, ",",
            "legacy_date_ranges AS (",
            "    SELECT account_id, DATE_FORMAT(get_date, '%Y-%m') AS y_month, YEAR(get_date) AS y_year, MAX(get_date) AS latest_date",
            "    FROM account_monitor",
            "    JOIN params p ON DATE_FORMAT(get_date, '%Y-%m') &gt;= p.start_month AND DATE_FORMAT(get_date, '%Y-%m') &lt;= p.end_month",
            "    WHERE DATE_FORMAT(get_date, '%Y-%m') &lt; '2026-04'",
            "    GROUP BY account_id, DATE_FORMAT(get_date, '%Y-%m'), YEAR(get_date)",
            "),",
            "legacy_base AS (",
            "    SELECT meta.data_type AS accountType, dr.y_month, dr.y_year,",
            "           CASE WHEN meta.data_type IN ('AD', 'QIANCHUAN') AND am.month_first_show_tag IN ('\u81ea\u8fd0\u8425', '\u8d70\u91cf') THEN '\u975e\u6536\u91cf' ELSE am.month_first_show_tag END AS pre_tag,",
            "           CASE WHEN meta.data_type IN ('AD', 'QIANCHUAN') AND am.show_tag IN ('\u81ea\u8fd0\u8425', '\u8d70\u91cf') THEN '\u975e\u6536\u91cf' ELSE am.show_tag END AS post_tag,",
            "           COALESCE(am.month_bidding_cost, 0) AS cost, CAST(am.account_id AS CHAR) AS account_id,",
            "           ", LEGACY_COMPANY_CASE, " AS company_belong",
            "    FROM account_monitor am",
            "    JOIN metadata_info meta ON am.account_id = meta.id",
            "    LEFT JOIN qw_wei_policy qw1 ON meta.parent_id = qw1.advertiser_id",
            "    LEFT JOIN qw_wei_policy qw2 ON JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.advertiser_name')) = qw2.advertiser_name",
            "    JOIN legacy_date_ranges dr ON am.account_id = dr.account_id AND am.get_date = dr.latest_date",
            "    WHERE meta.data_type IS NOT NULL AND (am.month_first_show_tag IS NOT NULL OR am.show_tag IS NOT NULL)",
            "      <if test=\"companyBelong != null and companyBelong != ''\"> AND ", LEGACY_COMPANY_CASE, " = #{companyBelong} </if>",
            "),",
            "ark_base AS (",
            "    SELECT ", ARK_ACCOUNT_TYPE_EXPR, " AS accountType,",
            "           DATE_FORMAT(STR_TO_DATE(ark.p_date, '%Y-%m-%d'), '%Y-%m') AS y_month,",
            "           YEAR(STR_TO_DATE(ark.p_date, '%Y-%m-%d')) AS y_year,",
            "           CASE WHEN ", ARK_ACCOUNT_TYPE_EXPR, " IN ('AD', 'QIANCHUAN') AND ", ARK_PRE_TAG_EXPR, " IN ('\u81ea\u8fd0\u8425', '\u8d70\u91cf') THEN '\u975e\u6536\u91cf' ELSE ", ARK_PRE_TAG_EXPR, " END AS pre_tag,",
            "           CASE WHEN ", ARK_ACCOUNT_TYPE_EXPR, " IN ('AD', 'QIANCHUAN') AND ", ARK_POST_TAG_EXPR, " IN ('\u81ea\u8fd0\u8425', '\u8d70\u91cf') THEN '\u975e\u6536\u91cf' ELSE ", ARK_POST_TAG_EXPR, " END AS post_tag,",
            "           COALESCE(ark.total_cost, 0) AS cost, ark.advertiser_id AS account_id, ", ARK_COMPANY_CASE, " AS company_belong",
            "    FROM tiktok_ark_cost_detail ark",
            "    LEFT JOIN qw_wei_policy qw1 ON CAST(ark.advertiser_id AS UNSIGNED) = qw1.advertiser_id",
            "    LEFT JOIN qw_wei_policy qw2 ON ark.customer_name = qw2.advertiser_name AND ark.account_type = qw2.account_type",
            "    JOIN params p ON DATE_FORMAT(STR_TO_DATE(ark.p_date, '%Y-%m-%d'), '%Y-%m') &gt;= p.start_month AND DATE_FORMAT(STR_TO_DATE(ark.p_date, '%Y-%m-%d'), '%Y-%m') &lt;= p.end_month",
            "    WHERE STR_TO_DATE(ark.p_date, '%Y-%m-%d') IS NOT NULL",
            "      AND DATE_FORMAT(STR_TO_DATE(ark.p_date, '%Y-%m-%d'), '%Y-%m') &gt;= '2026-04'",
            "      AND ark.account_type IS NOT NULL AND (ark.system_tag IS NOT NULL OR ark.pre_settlement_tag IS NOT NULL)",
            "      <if test=\"companyBelong != null and companyBelong != ''\"> AND ", ARK_COMPANY_CASE, " = #{companyBelong} </if>",
            "),",
            BASE_DATA_FROM_RANGE,
            "SELECT t.acc_type AS accountType, CAST(#{yYear} AS CHAR) AS yYear, t.tag AS tagType, '\u7533\u8bc9\u524d' AS tagCategory,",
            "       COALESCE(SUM(CASE WHEN b.pre_tag = t.tag THEN b.cost ELSE 0 END), 0) AS totalMonthlyCost,",
            "       COUNT(DISTINCT CASE WHEN b.pre_tag = t.tag THEN b.account_id END) AS accountCount",
            "FROM target_tags t LEFT JOIN base_data b ON b.accountType = t.acc_type",
            "GROUP BY t.acc_type, t.tag",
            "UNION ALL",
            "SELECT t.acc_type AS accountType, CAST(#{yYear} AS CHAR) AS yYear, t.tag AS tagType, '\u7533\u8bc9\u540e' AS tagCategory,",
            "       COALESCE(SUM(CASE WHEN b.post_tag = t.tag THEN b.cost ELSE 0 END), 0) AS totalMonthlyCost,",
            "       COUNT(DISTINCT CASE WHEN b.post_tag = t.tag THEN b.account_id END) AS accountCount",
            "FROM target_tags t LEFT JOIN base_data b ON b.accountType = t.acc_type",
            "GROUP BY t.acc_type, t.tag",
            "ORDER BY yYear, accountType, tagCategory, tagType",
            "</script>"
    })
    List<AccountUseStatDto> yearTagCompareList(@Param("yYear") String yYear, @Param("companyBelong") String companyBelong);

    @Select({
            "<script>",
            "WITH all_months AS (",
            "    SELECT DISTINCT DATE_FORMAT(get_date, '%Y-%m') AS y_month FROM account_monitor",
            "    WHERE DATE_FORMAT(get_date, '%Y-%m') &gt;= #{startTime} AND DATE_FORMAT(get_date, '%Y-%m') &lt;= #{endTime}",
            "      AND DATE_FORMAT(get_date, '%Y-%m') &lt; '2026-04'",
            "    UNION",
            "    SELECT DISTINCT DATE_FORMAT(STR_TO_DATE(p_date, '%Y-%m-%d'), '%Y-%m') AS y_month FROM tiktok_ark_cost_detail",
            "    WHERE STR_TO_DATE(p_date, '%Y-%m-%d') IS NOT NULL",
            "      AND DATE_FORMAT(STR_TO_DATE(p_date, '%Y-%m-%d'), '%Y-%m') &gt;= #{startTime}",
            "      AND DATE_FORMAT(STR_TO_DATE(p_date, '%Y-%m-%d'), '%Y-%m') &lt;= #{endTime}",
            "      AND DATE_FORMAT(STR_TO_DATE(p_date, '%Y-%m-%d'), '%Y-%m') &gt;= '2026-04'",
            "),",
            TARGET_TAGS, ",",
            LEGACY_BASE_FOR_RANGE, ",",
            ARK_BASE_FOR_RANGE, ",",
            BASE_DATA_FROM_RANGE,
            "SELECT t.acc_type AS accountType, m.y_month AS yMonth, t.tag AS tagType, '\u7533\u8bc9\u524d' AS tagCategory,",
            "       COALESCE(SUM(CASE WHEN b.pre_tag = t.tag THEN b.cost ELSE 0 END), 0) AS totalMonthlyCost,",
            "       COUNT(DISTINCT CASE WHEN b.pre_tag = t.tag THEN b.account_id END) AS accountCount",
            "FROM all_months m CROSS JOIN target_tags t",
            "LEFT JOIN base_data b ON b.accountType = t.acc_type AND b.y_month = m.y_month",
            "GROUP BY m.y_month, t.acc_type, t.tag",
            "UNION ALL",
            "SELECT t.acc_type AS accountType, m.y_month AS yMonth, t.tag AS tagType, '\u7533\u8bc9\u540e' AS tagCategory,",
            "       COALESCE(SUM(CASE WHEN b.post_tag = t.tag THEN b.cost ELSE 0 END), 0) AS totalMonthlyCost,",
            "       COUNT(DISTINCT CASE WHEN b.post_tag = t.tag THEN b.account_id END) AS accountCount",
            "FROM all_months m CROSS JOIN target_tags t",
            "LEFT JOIN base_data b ON b.accountType = t.acc_type AND b.y_month = m.y_month",
            "GROUP BY m.y_month, t.acc_type, t.tag",
            "ORDER BY yMonth, accountType, tagCategory, tagType",
            "</script>"
    })
    List<AccountUseStatDto> monthRangeTagCompareList(@Param("startTime") String startTime, @Param("endTime") String endTime, @Param("companyBelong") String companyBelong);

    @Select({
            "<script>",
            "WITH params AS (SELECT CONCAT(#{startTime}, '-01') AS start_month, CONCAT(#{endTime}, '-12') AS end_month),",
            "all_years AS (",
            "    SELECT DISTINCT YEAR(get_date) AS y_year FROM account_monitor",
            "    JOIN params p ON DATE_FORMAT(get_date, '%Y-%m') &gt;= p.start_month AND DATE_FORMAT(get_date, '%Y-%m') &lt;= p.end_month",
            "    WHERE DATE_FORMAT(get_date, '%Y-%m') &lt; '2026-04'",
            "    UNION",
            "    SELECT DISTINCT YEAR(STR_TO_DATE(p_date, '%Y-%m-%d')) AS y_year FROM tiktok_ark_cost_detail",
            "    JOIN params p ON DATE_FORMAT(STR_TO_DATE(p_date, '%Y-%m-%d'), '%Y-%m') &gt;= p.start_month AND DATE_FORMAT(STR_TO_DATE(p_date, '%Y-%m-%d'), '%Y-%m') &lt;= p.end_month",
            "    WHERE STR_TO_DATE(p_date, '%Y-%m-%d') IS NOT NULL",
            "      AND DATE_FORMAT(STR_TO_DATE(p_date, '%Y-%m-%d'), '%Y-%m') &gt;= '2026-04'",
            "),",
            TARGET_TAGS, ",",
            "legacy_date_ranges AS (",
            "    SELECT account_id, DATE_FORMAT(get_date, '%Y-%m') AS y_month, YEAR(get_date) AS y_year, MAX(get_date) AS latest_date",
            "    FROM account_monitor JOIN params p ON DATE_FORMAT(get_date, '%Y-%m') &gt;= p.start_month AND DATE_FORMAT(get_date, '%Y-%m') &lt;= p.end_month",
            "    WHERE DATE_FORMAT(get_date, '%Y-%m') &lt; '2026-04'",
            "    GROUP BY account_id, DATE_FORMAT(get_date, '%Y-%m'), YEAR(get_date)",
            "),",
            "legacy_base AS (",
            "    SELECT meta.data_type AS accountType, dr.y_month, dr.y_year,",
            "           CASE WHEN meta.data_type IN ('AD', 'QIANCHUAN') AND am.month_first_show_tag IN ('\u81ea\u8fd0\u8425', '\u8d70\u91cf') THEN '\u975e\u6536\u91cf' ELSE am.month_first_show_tag END AS pre_tag,",
            "           CASE WHEN meta.data_type IN ('AD', 'QIANCHUAN') AND am.show_tag IN ('\u81ea\u8fd0\u8425', '\u8d70\u91cf') THEN '\u975e\u6536\u91cf' ELSE am.show_tag END AS post_tag,",
            "           COALESCE(am.month_bidding_cost, 0) AS cost, CAST(am.account_id AS CHAR) AS account_id, ", LEGACY_COMPANY_CASE, " AS company_belong",
            "    FROM account_monitor am",
            "    JOIN metadata_info meta ON am.account_id = meta.id",
            "    LEFT JOIN qw_wei_policy qw1 ON meta.parent_id = qw1.advertiser_id",
            "    LEFT JOIN qw_wei_policy qw2 ON JSON_UNQUOTE(JSON_EXTRACT(meta.attributes, '$.advertiser_name')) = qw2.advertiser_name",
            "    JOIN legacy_date_ranges dr ON am.account_id = dr.account_id AND am.get_date = dr.latest_date",
            "    WHERE meta.data_type IS NOT NULL AND (am.month_first_show_tag IS NOT NULL OR am.show_tag IS NOT NULL)",
            "      <if test=\"companyBelong != null and companyBelong != ''\"> AND ", LEGACY_COMPANY_CASE, " = #{companyBelong} </if>",
            "),",
            "ark_base AS (",
            "    SELECT ", ARK_ACCOUNT_TYPE_EXPR, " AS accountType, DATE_FORMAT(STR_TO_DATE(ark.p_date, '%Y-%m-%d'), '%Y-%m') AS y_month,",
            "           YEAR(STR_TO_DATE(ark.p_date, '%Y-%m-%d')) AS y_year,",
            "           CASE WHEN ", ARK_ACCOUNT_TYPE_EXPR, " IN ('AD', 'QIANCHUAN') AND ", ARK_PRE_TAG_EXPR, " IN ('\u81ea\u8fd0\u8425', '\u8d70\u91cf') THEN '\u975e\u6536\u91cf' ELSE ", ARK_PRE_TAG_EXPR, " END AS pre_tag,",
            "           CASE WHEN ", ARK_ACCOUNT_TYPE_EXPR, " IN ('AD', 'QIANCHUAN') AND ", ARK_POST_TAG_EXPR, " IN ('\u81ea\u8fd0\u8425', '\u8d70\u91cf') THEN '\u975e\u6536\u91cf' ELSE ", ARK_POST_TAG_EXPR, " END AS post_tag,",
            "           COALESCE(ark.total_cost, 0) AS cost, ark.advertiser_id AS account_id, ", ARK_COMPANY_CASE, " AS company_belong",
            "    FROM tiktok_ark_cost_detail ark",
            "    LEFT JOIN qw_wei_policy qw1 ON CAST(ark.advertiser_id AS UNSIGNED) = qw1.advertiser_id",
            "    LEFT JOIN qw_wei_policy qw2 ON ark.customer_name = qw2.advertiser_name AND ark.account_type = qw2.account_type",
            "    JOIN params p ON DATE_FORMAT(STR_TO_DATE(ark.p_date, '%Y-%m-%d'), '%Y-%m') &gt;= p.start_month AND DATE_FORMAT(STR_TO_DATE(ark.p_date, '%Y-%m-%d'), '%Y-%m') &lt;= p.end_month",
            "    WHERE STR_TO_DATE(ark.p_date, '%Y-%m-%d') IS NOT NULL AND DATE_FORMAT(STR_TO_DATE(ark.p_date, '%Y-%m-%d'), '%Y-%m') &gt;= '2026-04'",
            "      AND ark.account_type IS NOT NULL AND (ark.system_tag IS NOT NULL OR ark.pre_settlement_tag IS NOT NULL)",
            "      <if test=\"companyBelong != null and companyBelong != ''\"> AND ", ARK_COMPANY_CASE, " = #{companyBelong} </if>",
            "),",
            BASE_DATA_FROM_RANGE,
            "SELECT t.acc_type AS accountType, CAST(y.y_year AS CHAR) AS yYear, t.tag AS tagType, '\u7533\u8bc9\u524d' AS tagCategory,",
            "       COALESCE(SUM(CASE WHEN b.pre_tag = t.tag THEN b.cost ELSE 0 END), 0) AS totalMonthlyCost,",
            "       COUNT(DISTINCT CASE WHEN b.pre_tag = t.tag THEN b.account_id END) AS accountCount",
            "FROM all_years y CROSS JOIN target_tags t",
            "LEFT JOIN base_data b ON b.accountType = t.acc_type AND b.y_year = y.y_year",
            "GROUP BY y.y_year, t.acc_type, t.tag",
            "UNION ALL",
            "SELECT t.acc_type AS accountType, CAST(y.y_year AS CHAR) AS yYear, t.tag AS tagType, '\u7533\u8bc9\u540e' AS tagCategory,",
            "       COALESCE(SUM(CASE WHEN b.post_tag = t.tag THEN b.cost ELSE 0 END), 0) AS totalMonthlyCost,",
            "       COUNT(DISTINCT CASE WHEN b.post_tag = t.tag THEN b.account_id END) AS accountCount",
            "FROM all_years y CROSS JOIN target_tags t",
            "LEFT JOIN base_data b ON b.accountType = t.acc_type AND b.y_year = y.y_year",
            "GROUP BY y.y_year, t.acc_type, t.tag",
            "ORDER BY yYear, accountType, tagCategory, tagType",
            "</script>"
    })
    List<AccountUseStatDto> yearRangeTagCompareList(@Param("startTime") String startTime, @Param("endTime") String endTime, @Param("companyBelong") String companyBelong);
}

