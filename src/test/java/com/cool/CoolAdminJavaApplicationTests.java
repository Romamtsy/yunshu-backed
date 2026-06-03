package com.cool;

import com.cool.modules.tiktok.service.impl.ChuanChuanFirstPublishMaterialServiceImpl;
import com.cool.modules.tiktok.service.impl.ChuanChuanHighQualityMaterialServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class CoolAdminJavaApplicationTests {

    @Autowired
    private ChuanChuanHighQualityMaterialServiceImpl highQualityMaterialService;

    @Autowired
    private ChuanChuanFirstPublishMaterialServiceImpl firstPublishMaterialService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void contextLoads() {
    }

    @Test
    void importChuanChuanMaterialExcels() {
        String highQualityPath = "D:/SDD/yunshu/downloads/激励洞察-2026年4-6月千川服务商能力建设激励-优质素材激励-指标披露_20260525_11_54_22633950 (1).xlsx";
        String firstPublishPath = "D:/SDD/yunshu/downloads/激励洞察-2026年4-6月千川服务商能力建设激励-首发素材激励-指标披露_20260525_11_55_22633956.xlsx";

        int highQualityCount = highQualityMaterialService.importLocalExcel(highQualityPath);
        int firstPublishCount = firstPublishMaterialService.importLocalExcel(firstPublishPath);

        System.out.println("Imported high quality rows: " + highQualityCount);
        System.out.println("Imported first publish rows: " + firstPublishCount);

        System.out.println(jdbcTemplate.queryForMap("""
                SELECT COUNT(*) AS total_rows,
                       SUM(customer_name IS NOT NULL) AS customer_name_rows,
                       SUM(agent_name IS NOT NULL) AS agent_name_rows,
                       SUM(high_quality_performance IS NOT NULL) AS performance_rows
                FROM tiktok_chuanchuan_high_quality_material
                """));
        System.out.println(jdbcTemplate.queryForMap("""
                SELECT COUNT(*) AS total_rows,
                       SUM(customer_name IS NOT NULL) AS customer_name_rows,
                       SUM(agent_name IS NOT NULL) AS agent_name_rows,
                       SUM(first_publish_performance IS NOT NULL) AS performance_rows
                FROM tiktok_chuanchuan_first_publish_material
                """));
    }

    @Test
    void countChuanChuanMaterialRows() {
        System.out.println(jdbcTemplate.queryForMap("""
                SELECT COUNT(*) AS total_rows,
                       SUM(customer_name IS NOT NULL) AS customer_name_rows,
                       SUM(agent_name IS NOT NULL) AS agent_name_rows,
                       SUM(high_quality_performance IS NOT NULL) AS performance_rows
                FROM tiktok_chuanchuan_high_quality_material
                """));
        System.out.println(jdbcTemplate.queryForMap("""
                SELECT COUNT(*) AS total_rows,
                       SUM(customer_name IS NOT NULL) AS customer_name_rows,
                       SUM(agent_name IS NOT NULL) AS agent_name_rows,
                       SUM(first_publish_performance IS NOT NULL) AS performance_rows
                FROM tiktok_chuanchuan_first_publish_material
                """));
    }

}
