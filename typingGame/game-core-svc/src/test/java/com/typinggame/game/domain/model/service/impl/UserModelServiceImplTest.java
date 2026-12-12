package com.typinggame.game.domain.model.service.impl;

import com.typinggame.game.domain.model.entity.ModelInitParams;
import com.typinggame.game.domain.model.entity.UserModelAdaptLog;
import com.typinggame.game.domain.model.entity.UserModelParams;
import com.typinggame.game.domain.model.repository.ModelInitParamsRepository;
import com.typinggame.game.domain.model.repository.UserModelAdaptLogRepository;
import com.typinggame.game.domain.model.repository.UserModelParamsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 用户模型参数门面：首次初始化并发回读兜底、系统初始化参数映射与查询透传。
 */
class UserModelServiceImplTest {

    private final UserModelParamsRepository userModelParamsRepository = mock(UserModelParamsRepository.class);
    private final ModelInitParamsRepository modelInitParamsRepository = mock(ModelInitParamsRepository.class);
    private final UserModelAdaptLogRepository userModelAdaptLogRepository = mock(UserModelAdaptLogRepository.class);
    private final UserModelParamsCreator userModelParamsCreator = mock(UserModelParamsCreator.class);
    private UserModelServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new UserModelServiceImpl(userModelParamsRepository, modelInitParamsRepository,
                userModelAdaptLogRepository, userModelParamsCreator);
    }

    @Test
    void findUserModelParamsDelegates() {
        Optional<UserModelParams> existing = Optional.of(new UserModelParams());
        when(userModelParamsRepository.findByUserIdAndGameMode(7, "endless")).thenReturn(existing);

        assertSame(existing, service.findUserModelParams(7, "endless"));
    }

    @Test
    void findOrCreateReturnsExistingWithoutInsert() {
        UserModelParams existing = new UserModelParams();
        when(userModelParamsRepository.findByUserIdAndGameMode(7, "endless")).thenReturn(Optional.of(existing));

        assertSame(existing, service.findOrCreateUserModelParams(7, "endless", UserModelParams::new));
        verifyNoInteractions(userModelParamsCreator);
    }

    @Test
    void findOrCreateInsertsCandidateWhenMissing() {
        UserModelParams candidate = new UserModelParams();
        when(userModelParamsRepository.findByUserIdAndGameMode(7, "endless")).thenReturn(Optional.empty());
        when(userModelParamsCreator.insert(candidate)).thenReturn(candidate);

        assertSame(candidate, service.findOrCreateUserModelParams(7, "endless", () -> candidate));
    }

    @Test
    void findOrCreateRecoversFromConcurrentInsertConflict() {
        UserModelParams winner = new UserModelParams();
        when(userModelParamsRepository.findByUserIdAndGameMode(7, "endless")).thenReturn(Optional.empty());
        // 唯一键冲突说明并发请求已插入，必须用新事务回读胜出行
        when(userModelParamsCreator.insert(any())).thenThrow(new DataIntegrityViolationException("dup"));
        when(userModelParamsCreator.findByUserIdAndGameMode(7, "endless")).thenReturn(Optional.of(winner));

        assertSame(winner, service.findOrCreateUserModelParams(7, "endless", UserModelParams::new));
    }

    @Test
    void findOrCreateFailsWhenConflictRowCannotBeReadBack() {
        when(userModelParamsRepository.findByUserIdAndGameMode(anyInt(), anyString())).thenReturn(Optional.empty());
        when(userModelParamsCreator.insert(any())).thenThrow(new DataIntegrityViolationException("dup"));
        when(userModelParamsCreator.findByUserIdAndGameMode(anyInt(), anyString())).thenReturn(Optional.empty());

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.findOrCreateUserModelParams(7, "endless", UserModelParams::new));
        assertEquals(true, error.getMessage().contains("userId=7"));
    }

    @Test
    void saveDelegates() {
        UserModelParams params = new UserModelParams();
        when(userModelParamsRepository.save(params)).thenReturn(params);
        assertSame(params, service.saveUserModelParams(params));

        UserModelAdaptLog log = new UserModelAdaptLog();
        when(userModelAdaptLogRepository.save(log)).thenReturn(log);
        assertSame(log, service.saveAdaptLog(log));
    }

    @Test
    void findInitParamsFallsBackToDefaults() {
        when(modelInitParamsRepository.findByGameMode("endless")).thenReturn(List.of());
        ModelInitParams defaults = service.findInitParams("endless");
        assertEquals(new ModelInitParams(), defaults);

        ModelInitParams configured = new ModelInitParams();
        when(modelInitParamsRepository.findByGameMode("limit")).thenReturn(List.of(configured));
        assertSame(configured, service.findInitParams("limit"));
    }

    @Test
    void bootstrapSkipsWhenNoSystemParams() {
        when(modelInitParamsRepository.findAll()).thenReturn(List.of());

        service.bootstrapUserModelParams(7);

        verifyNoInteractions(userModelParamsCreator);
    }

    @Test
    void bootstrapMapsEachModeWithDefaults() {
        ModelInitParams endless = new ModelInitParams();
        endless.setGameMode("endless");
        endless.setInitDifficulty(BigDecimal.valueOf(0.4));
        endless.setConsecutiveMismatchRound(null);
        endless.setLastAdjustTime(null);
        ModelInitParams limit = new ModelInitParams();
        limit.setGameMode("limit");
        limit.setLastAdjustTime(LocalDateTime.of(2026, 1, 1, 10, 0));
        when(modelInitParamsRepository.findAll()).thenReturn(List.of(endless, limit));
        when(userModelParamsRepository.findByUserIdAndGameMode(anyInt(), anyString())).thenReturn(Optional.empty());
        when(userModelParamsCreator.insert(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.bootstrapUserModelParams(7);

        ArgumentCaptor<UserModelParams> captor = ArgumentCaptor.forClass(UserModelParams.class);
        verify(userModelParamsCreator, times(2)).insert(captor.capture());
        UserModelParams first = captor.getAllValues().get(0);
        assertEquals(7, first.getUserId());
        assertEquals("endless", first.getGameMode());
        assertEquals(0, first.getLatestRound());
        assertEquals(BigDecimal.valueOf(0.4), first.getLastDifficulty());
        assertEquals(BigDecimal.valueOf(0.8), first.getCrossoverRate());
        assertEquals(BigDecimal.valueOf(0.1), first.getMutationRate());
        assertEquals(0, first.getConsecutiveMismatchRound());
        assertNull(first.getLastAdjustTime());

        UserModelParams second = captor.getAllValues().get(1);
        assertEquals("limit", second.getGameMode());
        assertEquals(java.sql.Timestamp.valueOf(LocalDateTime.of(2026, 1, 1, 10, 0)), second.getLastAdjustTime());
    }
}
