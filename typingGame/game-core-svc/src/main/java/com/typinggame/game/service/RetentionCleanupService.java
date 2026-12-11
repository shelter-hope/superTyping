package com.typinggame.game.service;

import com.typinggame.game.domain.game.repository.GameRoundRepository;
import com.typinggame.game.domain.game.repository.GameSessionRepository;
import com.typinggame.game.domain.game.repository.MonsterAttemptRepository;
import com.typinggame.game.domain.game.repository.MonsterParentRelationRepository;
import com.typinggame.game.domain.model.repository.UserModelAdaptLogRepository;
import com.typinggame.game.domain.record.repository.GameRecordRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

/**
 * 数据保留期清理：删除超过保留期的对局明细、轮次、怪物尝试与模型调优日志。
 * 汇总统计（user_daily_stats、character_stats 等聚合值）保留，不随明细删除。
 *
 * <p>默认 dry-run（只统计日志不删除）；生产启用需同时打开 enabled 并把 dry-run 置 false，
 * 且应先在 staging 观察日志中的影响行数。</p>
 */
@Service
public class RetentionCleanupService {

    private static final Logger log = LoggerFactory.getLogger(RetentionCleanupService.class);
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private final MonsterParentRelationRepository parentRelationRepository;
    private final MonsterAttemptRepository attemptRepository;
    private final GameRoundRepository roundRepository;
    private final GameSessionRepository sessionRepository;
    private final GameRecordRepository recordRepository;
    private final UserModelAdaptLogRepository adaptLogRepository;

    @Value("${retention.cleanup.game-session-days:730}")
    private long sessionRetentionDays;
    @Value("${retention.cleanup.game-record-days:730}")
    private long recordRetentionDays;
    @Value("${retention.cleanup.model-log-days:730}")
    private long modelLogRetentionDays;
    @Value("${retention.cleanup.dry-run:true}")
    private boolean dryRun;

    public RetentionCleanupService(MonsterParentRelationRepository parentRelationRepository,
                                   MonsterAttemptRepository attemptRepository,
                                   GameRoundRepository roundRepository,
                                   GameSessionRepository sessionRepository,
                                   GameRecordRepository recordRepository,
                                   UserModelAdaptLogRepository adaptLogRepository) {
        this.parentRelationRepository = parentRelationRepository;
        this.attemptRepository = attemptRepository;
        this.roundRepository = roundRepository;
        this.sessionRepository = sessionRepository;
        this.recordRepository = recordRepository;
        this.adaptLogRepository = adaptLogRepository;
    }

    /** 执行一次清理；返回命中的明细行数合计（dry-run 时为预估行数）。 */
    @Transactional
    public long cleanup() {
        LocalDateTime now = LocalDateTime.now(ZONE);
        Date sessionCutoff = toDate(now.minusDays(sessionRetentionDays));
        Date recordCutoff = toDate(now.minusDays(recordRetentionDays));
        LocalDateTime logCutoff = now.minusDays(modelLogRetentionDays);

        long relations = parentRelationRepository.countBySessionStartTimeBefore(sessionCutoff);
        long attempts = attemptRepository.countBySessionStartTimeBefore(sessionCutoff);
        long rounds = roundRepository.countBySessionStartTimeBefore(sessionCutoff);
        long sessions = sessionRepository.countByStartTimeBefore(sessionCutoff);
        long records = recordRepository.countByCreateTimeBefore(recordCutoff);
        long modelLogs = adaptLogRepository.countByLogTimeBefore(logCutoff);
        long total = relations + attempts + rounds + sessions + records + modelLogs;

        if (dryRun) {
            log.info("保留期清理试运行(未删除): 遗传关系={}, 怪物尝试={}, 轮次={}, 会话={}, 对局明细={}, 模型日志={}",
                    relations, attempts, rounds, sessions, records, modelLogs);
            return total;
        }

        // 先子后父：遗传关系依赖尝试，尝试/轮次依赖会话
        int deletedRelations = parentRelationRepository.deleteBySessionStartTimeBefore(sessionCutoff);
        int deletedAttempts = attemptRepository.deleteBySessionStartTimeBefore(sessionCutoff);
        int deletedRounds = roundRepository.deleteBySessionStartTimeBefore(sessionCutoff);
        int deletedSessions = sessionRepository.deleteByStartTimeBefore(sessionCutoff);
        int deletedRecords = recordRepository.deleteByCreateTimeBefore(recordCutoff);
        int deletedLogs = adaptLogRepository.deleteByLogTimeBefore(logCutoff);
        log.info("保留期清理完成: 遗传关系={}, 怪物尝试={}, 轮次={}, 会话={}, 对局明细={}, 模型日志={}",
                deletedRelations, deletedAttempts, deletedRounds, deletedSessions, deletedRecords, deletedLogs);
        return (long) deletedRelations + deletedAttempts + deletedRounds + deletedSessions + deletedRecords + deletedLogs;
    }

    private static Date toDate(LocalDateTime dateTime) {
        return Date.from(dateTime.atZone(ZONE).toInstant());
    }
}
