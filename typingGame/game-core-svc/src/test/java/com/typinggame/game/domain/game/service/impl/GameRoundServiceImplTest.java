package com.typinggame.game.domain.game.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.dto.game.GameRoundCompleteDTO;
import com.typinggame.dto.game.GameRoundCompleteResultDTO;
import com.typinggame.dto.game.MonsterDataDTO;
import com.typinggame.game.domain.game.entity.GameRound;
import com.typinggame.game.domain.game.entity.GameSession;
import com.typinggame.game.domain.game.entity.MonsterAttempt;
import com.typinggame.game.domain.game.entity.MonsterParentRelation;
import com.typinggame.game.domain.model.entity.UserModelAdaptLog;
import com.typinggame.game.domain.game.repository.GameRoundRepository;
import com.typinggame.game.domain.game.repository.GameSessionRepository;
import com.typinggame.game.domain.game.repository.MonsterAttemptRepository;
import com.typinggame.game.domain.game.repository.MonsterParentRelationRepository;
import com.typinggame.game.domain.model.service.UserModelService;
import com.typinggame.game.domain.game.service.rule.RuleConfigProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GameRoundServiceImplTest {
    private GameSessionRepository sessionRepository;
    private GameRoundRepository roundRepository;
    private MonsterAttemptRepository attemptRepository;
    private MonsterParentRelationRepository parentRelationRepository;
    private UserModelService userModelService;
    private GameRoundServiceImpl service;
    private GameSession session;
    private GameRound round;

    @BeforeEach
    void setUp() throws Exception {
        sessionRepository = mock(GameSessionRepository.class);
        roundRepository = mock(GameRoundRepository.class);
        attemptRepository = mock(MonsterAttemptRepository.class);
        parentRelationRepository = mock(MonsterParentRelationRepository.class);
        userModelService = mock(UserModelService.class);
        service = new GameRoundServiceImpl(
                sessionRepository,
                roundRepository,
                attemptRepository,
                parentRelationRepository,
                userModelService,
                new ObjectMapper(),
                RuleConfigProvider.DEFAULTS);

        session = new GameSession();
        session.setSessionId(10L);
        session.setUserId(7);
        session.setGameMode("ENDLESS");
        session.setCurrentRound(0);
        when(sessionRepository.findBySessionIdAndUserId(10L, 7)).thenReturn(Optional.of(session));
        when(userModelService.saveAdaptLog(any(UserModelAdaptLog.class))).thenAnswer(invocation -> invocation.getArgument(0));

        MonsterDataDTO planMonster = new MonsterDataDTO();
        planMonster.setMonsterKey("round-1-monster-0");
        planMonster.setMonsterType("NORMAL");
        planMonster.setTargetStr("abc");
        planMonster.setScore(20);
        planMonster.setGeneration(0);

        round = new GameRound();
        round.setRoundId(100L);
        round.setSessionId(10L);
        round.setRoundNum(1);
        round.setPlanVersion(3L);
        round.setPlanPayload(new ObjectMapper().writeValueAsString(List.of(planMonster)));
        round.setStatus("CREATED");
        when(roundRepository.findBySessionIdAndRoundNum(10L, 1)).thenReturn(Optional.of(round));
        when(attemptRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void completesRoundAndCalculatesVerifiedMetrics() {
        GameRoundCompleteResultDTO result = service.completeRound(7, request(monster("round-1-monster-0", "KILLED", 3, 3, 0)));

        assertEquals(new BigDecimal("1.0000"), result.getVerifiedAccuracy());
        assertEquals(new BigDecimal("1.0000"), result.getKillRate());
        assertEquals(20, result.getVerifiedScore());
        assertEquals("COMPLETED", round.getStatus());
        assertNotNull(round.getDifficultyAfter());

        ArgumentCaptor<UserModelAdaptLog> captor = ArgumentCaptor.forClass(UserModelAdaptLog.class);
        verify(userModelService).saveAdaptLog(captor.capture());
        UserModelAdaptLog log = captor.getValue();
        assertNull(log.getGameRecordId());
        assertEquals("ENDLESS", log.getGameMode());
        assertEquals(10L, log.getSessionId());
        assertEquals("HIGH_ACCURACY_ADVANCE", log.getTriggerRule());
        assertNotNull(log.getAdjustParams());
    }

    @Test
    void repeatedCompletionReturnsExistingResult() {
        MonsterAttempt existing = new MonsterAttempt();
        existing.setResult("KILLED");
        existing.setVerifiedScore(20);
        existing.setInputCount(3);
        existing.setCorrectCount(3);
        when(attemptRepository.findByRoundId(100L)).thenReturn(List.of(existing));

        service.completeRound(7, request(monster("round-1-monster-0", "KILLED", 3, 3, 0)));
        GameRoundCompleteResultDTO result = service.completeRound(7, request(monster("round-1-monster-0", "KILLED", 3, 3, 0)));

        assertEquals(20, result.getVerifiedScore());
        assertEquals("COMPLETED", result.getStatus());
    }

    @Test
    void rejectsMonsterOutsideRoundPlan() {
        assertThrows(IllegalArgumentException.class,
                () -> service.completeRound(7, request(monster("other", "KILLED", 3, 3, 0))));
    }

    @Test
    void rejectsUnknownSessionAndRound() {
        when(sessionRepository.findBySessionIdAndUserId(10L, 7)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class,
                () -> service.completeRound(7, request(monster("round-1-monster-0", "KILLED", 3, 3, 0))));

        when(sessionRepository.findBySessionIdAndUserId(10L, 7)).thenReturn(Optional.of(session));
        when(roundRepository.findBySessionIdAndRoundNum(10L, 1)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class,
                () -> service.completeRound(7, request(monster("round-1-monster-0", "KILLED", 3, 3, 0))));
    }

    @Test
    void rejectsVersionMismatchBadStatusAndOversizedReport() {
        GameRoundCompleteDTO stale = request(monster("round-1-monster-0", "KILLED", 3, 3, 0));
        stale.setPlanVersion(2L);
        assertThrows(IllegalArgumentException.class, () -> service.completeRound(7, stale));

        round.setStatus("RUNNING");
        assertThrows(IllegalArgumentException.class,
                () -> service.completeRound(7, request(monster("round-1-monster-0", "KILLED", 3, 3, 0))));

        round.setStatus("CREATED");
        assertThrows(IllegalArgumentException.class, () -> service.completeRound(7, request(List.of(
                monster("round-1-monster-0", "KILLED", 3, 3, 0),
                monster("round-1-monster-0", "KILLED", 3, 3, 0)))));
    }

    @Test
    void rejectsInconsistentStatsAndInvalidResults() {
        // 输入数超过 10000
        assertThrows(IllegalArgumentException.class,
                () -> service.completeRound(7, request(monster("round-1-monster-0", "MISSED", 10001, 0, 0))));
        // 错误数大于输入数
        assertThrows(IllegalArgumentException.class,
                () -> service.completeRound(7, request(monster("round-1-monster-0", "MISSED", 2, 0, 3))));
        // 正确 + 错误 != 输入
        assertThrows(IllegalArgumentException.class,
                () -> service.completeRound(7, request(monster("round-1-monster-0", "MISSED", 5, 1, 0))));
        // 结果枚举之外的值
        assertThrows(IllegalArgumentException.class,
                () -> service.completeRound(7, request(monster("round-1-monster-0", "CHEAT", 0, 0, 0))));
        // 击杀但正确输入数不足目标长度
        assertThrows(IllegalArgumentException.class,
                () -> service.completeRound(7, request(monster("round-1-monster-0", "KILLED", 2, 2, 0))));
    }

    @Test
    void handlesKeylessMonsterNullErrorCountAndGenerationFallback() throws Exception {
        MonsterDataDTO planMonster = new MonsterDataDTO();
        planMonster.setMonsterType("NORMAL");
        planMonster.setTargetStr("abc");
        planMonster.setScore(20);
        round.setPlanPayload(new ObjectMapper().writeValueAsString(List.of(planMonster)));

        MonsterDataDTO reported = new MonsterDataDTO();
        reported.setMonsterType("NORMAL");
        reported.setTargetStr("abc");
        reported.setResult("missed");
        reported.setInputCount(2);
        reported.setCorrectCount(0);
        reported.setInputErrorCount(2);
        reported.setGeneration(null);

        GameRoundCompleteResultDTO result = service.completeRound(7, request(reported));

        assertEquals("COMPLETED", result.getStatus());
        assertEquals(new BigDecimal("0.0000"), result.getVerifiedAccuracy());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<MonsterAttempt>> attempts = ArgumentCaptor.forClass(List.class);
        verify(attemptRepository).saveAll(attempts.capture());
        MonsterAttempt attempt = attempts.getValue().get(0);
        assertEquals("NORMAL|abc#0", attempt.getMonsterKey());
        assertEquals(2, attempt.getErrorCount());
        assertEquals(0, attempt.getGeneration());
        assertEquals("MISSED", attempt.getResult());
        assertEquals(0, attempt.getVerifiedScore());
    }

    @Test
    void blankResultWithNoTypedInputUsesSmoothProgress() {
        MonsterDataDTO reported = monster("round-1-monster-0", null, 0, 0, 0);

        GameRoundCompleteResultDTO result = service.completeRound(7, request(reported));

        assertEquals("COMPLETED", result.getStatus());
        ArgumentCaptor<UserModelAdaptLog> captor = ArgumentCaptor.forClass(UserModelAdaptLog.class);
        verify(userModelService).saveAdaptLog(captor.capture());
        assertEquals("SMOOTH_ROUND_PROGRESS", captor.getValue().getTriggerRule());
        assertEquals(true, captor.getValue().getAdjustParams().contains("\"accuracy\":null"));
    }

    @Test
    void savesParentRelationsAndRejectsMissingParents() {
        MonsterDataDTO first = monster("round-1-monster-0", "KILLED", 3, 3, 0);
        first.setParentAttemptAId(55L);
        first.setParentAttemptBId(66L);
        first.setCrossoverPoint(2);
        first.setMutationRate(new BigDecimal("0.1"));
        first.setMutationPositions("1");
        first.setMutationChars("x");
        when(attemptRepository.existsById(55L)).thenReturn(true);
        when(attemptRepository.existsById(66L)).thenReturn(true);

        service.completeRound(7, request(first));

        ArgumentCaptor<MonsterParentRelation> relation = ArgumentCaptor.forClass(MonsterParentRelation.class);
        verify(parentRelationRepository).save(relation.capture());
        assertEquals(55L, relation.getValue().getParentAAttemptId());
        assertEquals(66L, relation.getValue().getParentBAttemptId());
        assertEquals(2, relation.getValue().getCrossoverPoint());
        assertEquals("1", relation.getValue().getMutationPositions());

        round.setStatus("CREATED");
        MonsterDataDTO orphan = monster("round-1-monster-0", "KILLED", 3, 3, 0);
        orphan.setParentAttemptAId(999L);
        when(attemptRepository.existsById(999L)).thenReturn(false);
        assertThrows(IllegalArgumentException.class, () -> service.completeRound(7, request(orphan)));
    }

    @Test
    void rejectsDuplicateReportsWhenPlanExhaustedAndBrokenPayload() throws Exception {
        MonsterDataDTO firstPlan = new MonsterDataDTO();
        firstPlan.setMonsterType("NORMAL");
        firstPlan.setTargetStr("abc");
        firstPlan.setScore(20);
        MonsterDataDTO secondPlan = new MonsterDataDTO();
        secondPlan.setMonsterType("ATTACK");
        secondPlan.setTargetStr("xyz");
        secondPlan.setScore(20);
        round.setPlanPayload(new ObjectMapper().writeValueAsString(List.of(firstPlan, secondPlan)));

        assertThrows(IllegalArgumentException.class, () -> service.completeRound(7, request(List.of(
                monster("round-1-monster-0", "KILLED", 3, 3, 0),
                monster("round-1-monster-0", "KILLED", 3, 3, 0)))));

        round.setPlanPayload("{broken");
        assertThrows(IllegalStateException.class,
                () -> service.completeRound(7, request(monster("round-1-monster-0", "KILLED", 3, 3, 0))));
    }

    @Test
    void repeatedCompletionWithoutAttemptsYieldsZeroRates() {
        round.setStatus("COMPLETED");
        when(attemptRepository.findByRoundId(100L)).thenReturn(List.of());

        GameRoundCompleteResultDTO result = service.completeRound(7, request(monster("round-1-monster-0", "KILLED", 3, 3, 0)));

        assertEquals(BigDecimal.ZERO, result.getKillRate());
        assertEquals(0, result.getAttemptCount());
    }

    private GameRoundCompleteDTO request(MonsterDataDTO monster) {
        return request(List.of(monster));
    }

    private GameRoundCompleteDTO request(List<MonsterDataDTO> monsters) {
        GameRoundCompleteDTO request = new GameRoundCompleteDTO();
        request.setSessionId(10L);
        request.setRoundNum(1);
        request.setPlanVersion(3L);
        request.setMonsters(monsters);
        return request;
    }

    private MonsterDataDTO monster(String key, String result, int input, int correct, int errors) {
        MonsterDataDTO monster = new MonsterDataDTO();
        monster.setMonsterKey(key);
        monster.setMonsterType("NORMAL");
        monster.setTargetStr("abc");
        monster.setResult(result);
        monster.setInputCount(input);
        monster.setCorrectCount(correct);
        monster.setErrorCount(errors);
        return monster;
    }
}
