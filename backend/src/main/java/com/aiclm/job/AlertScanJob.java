package com.aiclm.job;

import com.aiclm.service.AlertService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 预警调度：定时扫描履约节点并重试投递失败的消息
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AlertScanJob {

    private final AlertService alertService;

    @Scheduled(cron = "${app.job.alert-scan-cron}")
    public void scan() {
        int created = alertService.scan();
        log.info("履约预警扫描完成，新增预警 {} 条", created);
    }

    @Scheduled(cron = "${app.job.alert-retry-cron}")
    public void retry() {
        int retried = alertService.retryFailed();
        if (retried > 0) {
            log.info("预警投递重试 {} 条", retried);
        }
    }
}
