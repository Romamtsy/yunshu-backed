package com.cool.modules.task.run;

import com.cool.modules.tiktok.service.ArkCostService;
import com.cool.modules.tiktok.service.BasicDataService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.quartz.JobExecutionContext;
import org.springframework.scheduling.quartz.QuartzJobBean;
import org.springframework.stereotype.Component;

/**
 * TikTok Ark cost T-1 sync job.
 *
 * It can be registered directly with Quartz, or called by the existing
 * task_info.service mechanism with: accountSyncJob.run()
 */
@Slf4j
@Component("accountSyncJob")
@RequiredArgsConstructor
public class AccountSyncJob extends QuartzJobBean {

    private final ArkCostService arkCostService;
    private final BasicDataService basicDataService;

    public void run() {
        log.info("TikTok Ark cost T-1 sync started");
        arkCostService.syncArkCostData();
        basicDataService.updateDailyBaseData();
        log.info("TikTok Ark cost T-1 sync finished");
    }

    @Override
    protected void executeInternal(JobExecutionContext context) {
        try {
            run();
        } catch (Exception e) {
            throw new RuntimeException("Account T-1 sync failed", e);
        }
    }
}
