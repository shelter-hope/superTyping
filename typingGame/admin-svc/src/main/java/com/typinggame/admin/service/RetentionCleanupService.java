package com.typinggame.admin.service;

import com.typinggame.admin.repository.AdminOperationLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 后台操作日志保留期清理：默认 12 个月，到期后删除整条审计记录。
 * 未到期日志不删除；账号注销时只做操作人匿名化（见 AccountDataDeletionService）。
 */
@Service
public class RetentionCleanupService {

    private static final Logger log = LoggerFactory.getLogger(RetentionCleanupService.class);
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private final AdminOperationLogRepository operationLogRepository;

    @Value("${retention.cleanup.admin-log-days:365}")
    private long logRetentionDays;
    @Value("${retention.cleanup.dry-run:true}")
    private boolean dryRun;

    public RetentionCleanupService(AdminOperationLogRepository operationLogRepository) {
        this.operationLogRepository = operationLogRepository;
    }

    /** 执行一次清理；返回受影响行数（dry-run 时为预估行数）。 */
    @Transactional
    public long cleanup() {
        LocalDateTime cutoff = LocalDateTime.now(ZONE).minusDays(logRetentionDays);
        long logs = operationLogRepository.countByCreateTimeBefore(cutoff);
        if (dryRun) {
            log.info("后台日志保留期清理试运行(未删除): 日志={}", logs);
            return logs;
        }
        int deleted = operationLogRepository.deleteByCreateTimeBefore(cutoff);
        log.info("后台日志保留期清理完成: 日志={}", deleted);
        return deleted;
    }
}
