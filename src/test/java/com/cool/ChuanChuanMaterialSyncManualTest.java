package com.cool;

import com.cool.modules.tiktok.service.impl.ChuanChuanFirstPublishMaterialServiceImpl;
import com.cool.modules.tiktok.service.impl.ChuanChuanHighQualityMaterialServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Arrays;
import java.util.List;

@SpringBootTest
public class ChuanChuanMaterialSyncManualTest {

    @Autowired
    private ChuanChuanHighQualityMaterialServiceImpl highQualityMaterialService;

    @Autowired
    private ChuanChuanFirstPublishMaterialServiceImpl firstPublishMaterialService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void syncMaterials() {
        String accessToken = System.getenv("OE_ACCESS_TOKEN");
        String advertiserIdsText = System.getenv("OE_ADVERTISER_IDS");

        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalArgumentException("Missing environment variable: OE_ACCESS_TOKEN");
        }
        if (advertiserIdsText == null || advertiserIdsText.isBlank()) {
            throw new IllegalArgumentException("Missing environment variable: OE_ADVERTISER_IDS");
        }

        List<String> advertiserIds = Arrays.stream(advertiserIdsText.split(","))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .toList();

        int highQualityCount = highQualityMaterialService.syncHighQualityMaterials(accessToken, advertiserIds);
        int firstPublishCount = firstPublishMaterialService.syncFirstPublishMaterials(accessToken, advertiserIds);

        System.out.println("Synced high quality materials: " + highQualityCount);
        System.out.println("Synced first publish materials: " + firstPublishCount);
    }

    @Test
    void countTodayMaterials() {
        String sql = """
                SELECT 'high_quality' AS table_name, advertiser_id, COUNT(*) AS rows_today
                FROM tiktok_chuanchuan_high_quality_material
                WHERE create_time >= CURDATE()
                  AND create_time < DATE_ADD(CURDATE(), INTERVAL 1 DAY)
                  AND advertiser_id IN ('1825556412122506','1779271778331655')
                GROUP BY advertiser_id
                UNION ALL
                SELECT 'first_publish' AS table_name, advertiser_id, COUNT(*) AS rows_today
                FROM tiktok_chuanchuan_first_publish_material
                WHERE create_time >= CURDATE()
                  AND create_time < DATE_ADD(CURDATE(), INTERVAL 1 DAY)
                  AND advertiser_id IN ('1825556412122506','1779271778331655')
                GROUP BY advertiser_id
                ORDER BY table_name, advertiser_id
                """;

        jdbcTemplate.queryForList(sql).forEach(System.out::println);
    }
}
