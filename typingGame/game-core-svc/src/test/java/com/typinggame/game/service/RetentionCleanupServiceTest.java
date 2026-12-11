package com.typinggame.game.service;

import com.typinggame.game.domain.game.repository.GameRoundRepository;
import com.typinggame.game.domain.game.repository.GameSessionRepository;
import com.typinggame.game.domain.game.repository.MonsterAttemptRepository;
import com.typinggame.game.domain.game.repository.MonsterParentRelationRepository;
import com.typinggame.game.domain.model.repository.UserModelAdaptLogRepository;
import com.typinggame.game.domain.record.repository.GameRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RetentionCleanupServiceTest {

    private MonsterParentRelationRepository parentRelationRepository;
    private MonsterAttemptRepository attemptRepository;
    private GameRoundRepository roundRepository;
    private GameSessionRepository sessionRepository;
    private GameRecordRepository recordRepository;
    private UserModelAdaptLogRepository adaptLogRepository;
    private RetentionCleanupService service;

    @BeforeEach
    void setUp() {
        parentRelationRepository = mock(MonsterParentRelationRepository.class);
        attemptRepository = mock(MonsterAttemptRepository.class);
        roundRepository = mock(GameRoundRepository.class);
        sessionRepository = mock(GameSessionRepository.class);
        recordRepository = mock(GameRecordRepository.class);
        adaptLogRepository = mock(UserModelAdaptLogRepository.class);
        service = new RetentionCleanupService(parentRelationRepository, attemptRepository, roundRepository,
                sessionRepository, recordRepository, adaptLogRepository);
        ReflectionTestUtils.setField(service, "sessionRetentionDays", 730L);
        ReflectionTestUtils.setField(service, "recordRetentionDays", 730L);
        ReflectionTestUtils.setField(service, "modelLogRetentionDays", 730L);
    }

    @Test
    void dryRunOnlyCountsAndNeverDeletes() {
        ReflectionTestUtils.setField(service, "dryRun", true);
        when(parentRelationRepository.countBySessionStartTimeBefore(any())).thenReturn(1L);
        when(attemptRepository.countBySessionStartTimeBefore(any())).thenReturn(2L);
        when(roundRepository.countBySessionStartTimeBefore(any())).thenReturn(3L);
        when(sessionRepository.countByStartTimeBefore(any())).thenReturn(4L);
        when(recordRepository.countByCreateTimeBefore(any())).thenReturn(5L);
        when(adaptLogRepository.countByLogTimeBefore(any())).thenReturn(6L);

        assertThat(service.cleanup()).isEqualTo(21L);

        verify(parentRelationRepository, never()).deleteBySessionStartTimeBefore(any());
        verify(attemptRepository, never()).deleteBySessionStartTimeBefore(any());
        verify(roundRepository, never()).deleteBySessionStartTimeBefore(any());
        verify(sessionRepository, never()).deleteByStartTimeBefore(any());
        verify(recordRepository, never()).deleteByCreateTimeBefore(any());
        verify(adaptLogRepository, never()).deleteByLogTimeBefore(any());
    }

    @Test
    void realRunDeletesChildrenBeforeParents() {
        ReflectionTestUtils.setField(service, "dryRun", false);
        when(parentRelationRepository.deleteBySessionStartTimeBefore(any())).thenReturn(1);
        when(attemptRepository.deleteBySessionStartTimeBefore(any())).thenReturn(2);
        when(roundRepository.deleteBySessionStartTimeBefore(any())).thenReturn(3);
        when(sessionRepository.deleteByStartTimeBefore(any())).thenReturn(4);
        when(recordRepository.deleteByCreateTimeBefore(any())).thenReturn(5);
        when(adaptLogRepository.deleteByLogTimeBefore(any())).thenReturn(6);

        assertThat(service.cleanup()).isEqualTo(21L);

        InOrder order = inOrder(parentRelationRepository, attemptRepository, roundRepository, sessionRepository);
        order.verify(parentRelationRepository).deleteBySessionStartTimeBefore(any());
        order.verify(attemptRepository).deleteBySessionStartTimeBefore(any());
        order.verify(roundRepository).deleteBySessionStartTimeBefore(any());
        order.verify(sessionRepository).deleteByStartTimeBefore(any());
        verify(recordRepository).deleteByCreateTimeBefore(any());
        verify(adaptLogRepository).deleteByLogTimeBefore(any());
    }

    @Test
    void cutoffUsesRetentionDaysInShanghaiZone() {
        ReflectionTestUtils.setField(service, "dryRun", true);
        LocalDateTime expected = LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai")).minusDays(730);

        service.cleanup();

        org.mockito.ArgumentCaptor<Date> sessionCaptor = org.mockito.ArgumentCaptor.forClass(Date.class);
        org.mockito.ArgumentCaptor<LocalDateTime> logCaptor = org.mockito.ArgumentCaptor.forClass(LocalDateTime.class);
        verify(sessionRepository).countByStartTimeBefore(sessionCaptor.capture());
        verify(adaptLogRepository).countByLogTimeBefore(logCaptor.capture());
        // 允许任务执行瞬间的秒级偏差
        assertThat(sessionCaptor.getValue().toInstant()).isBetween(
                expected.minusSeconds(5).atZone(java.time.ZoneId.of("Asia/Shanghai")).toInstant(),
                expected.plusSeconds(5).atZone(java.time.ZoneId.of("Asia/Shanghai")).toInstant());
        assertThat(logCaptor.getValue()).isBetween(expected.minusSeconds(5), expected.plusSeconds(5));
    }
}
