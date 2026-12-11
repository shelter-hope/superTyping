package com.typinggame.chat.service.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 每日聊天保留期清理任务：默认关闭，需配置 retention.cleanup.enabled=true 才会注册。
 * 单次失败仅记录日志，避免调度线程被终止。
 */
@Component
@ConditionalOnProperty(name = "retention.cleanup.enabled", havingValue = "true")
public class RetentionCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(RetentionCleanupJob.class);

    private final RetentionCleanupService retentionCleanupService;

    public RetentionCleanupJob(RetentionCleanupService retentionCleanupService) {
        this.retentionCleanupService = retentionCleanupService;
    }

    @Scheduled(cron = "${retention.cleanup.cron:0 40 3 * * ?}")
    public void run() {
        try {
            retentionCleanupService.cleanup();
        } catch (RuntimeException exception) {
            log.error("聊天数据保留期清理失败", exception);
        }
    }
}
