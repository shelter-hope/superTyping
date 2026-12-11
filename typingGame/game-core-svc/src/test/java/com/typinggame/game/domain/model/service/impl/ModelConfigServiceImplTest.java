package com.typinggame.game.domain.model.service.impl;

import com.typinggame.enums.GameMode;
import com.typinggame.game.domain.game.entity.SystemMonsterCommoConfig;
import com.typinggame.game.domain.game.service.MonsterCommoConfigService;
import com.typinggame.game.domain.model.entity.ModelConstant;
import com.typinggame.game.domain.model.entity.ModelInitParams;
import com.typinggame.game.domain.model.entity.UserModelParams;
import com.typinggame.game.domain.model.repository.ModelConstantRepository;
import com.typinggame.game.domain.model.repository.ModelInitParamsRepository;
import com.typinggame.game.domain.model.repository.UserModelParamsRepository;
import com.typinggame.game.domain.model.service.ModelConfigSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 模型配置分层读取护栏：用户覆盖模式、模式覆盖默认、平台常量与边界独立注入。
 */
class ModelConfigServiceImplTest {

    private final ModelInitParamsRepository modelInitParamsRepository = mock(ModelInitParamsRepository.class);
    private final ModelConstantRepository modelConstantRepository = mock(ModelConstantRepository.class);
    private final UserModelParamsRepository userModelParamsRepository = mock(UserModelParamsRepository.class);
    private final MonsterCommoConfigService monsterCommoConfigService = mock(MonsterCommoConfigService.class);
    private ModelConfigServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ModelConfigServiceImpl(modelInitParamsRepository, modelConstantRepository,
                userModelParamsRepository, monsterCommoConfigService);
    }

    @Test
    void userOverridesModeAndPlatformValues() {
        ModelInitParams mode = new ModelInitParams();
        mode.setInitDifficulty(BigDecimal.valueOf(0.40));
        mode.setWeightRealAccuracy(BigDecimal.valueOf(0.30));
        mode.setWeightRealSpeed(BigDecimal.valueOf(0.30));
        mode.setMaxAdjustRatio(BigDecimal.valueOf(0.20));
        UserModelParams user = new UserModelParams();
        user.setLastDifficulty(BigDecimal.valueOf(0.70));
        user.setLastAdjustTime(new Date(1_700_000_000_000L));
        user.setWeightRealAccuracy(BigDecimal.valueOf(0.55));
        ModelConstant constants = new ModelConstant();
        constants.setMaxSpeed(BigDecimal.valueOf(420));
        constants.setRefPeakSpeed(BigDecimal.valueOf(300));
        SystemMonsterCommoConfig bounds = new SystemMonsterCommoConfig();
        bounds.setMinSpeed(BigDecimal.valueOf(0.8));
        bounds.setMaxSpeed(BigDecimal.valueOf(2.6));
        bounds.setMinStrLength(2);
        bounds.setMaxStrLength(12);

        when(modelInitParamsRepository.findByGameMode(GameMode.ENDLESS_ADAPT.name())).thenReturn(List.of(mode));
        when(userModelParamsRepository.findByUserIdAndGameMode(7, GameMode.ENDLESS_ADAPT.name()))
                .thenReturn(Optional.of(user));
        when(modelConstantRepository.findAll()).thenReturn(List.of(constants));
        when(monsterCommoConfigService.getBounds()).thenReturn(bounds);

        ModelConfigSnapshot snapshot = service.resolve(7, GameMode.ENDLESS_ADAPT);

        assertEquals(BigDecimal.valueOf(0.55), snapshot.getWeightRealAccuracy());
        assertEquals("USER", snapshot.getSources().get("weightRealAccuracy"));
        assertEquals(BigDecimal.valueOf(0.30), snapshot.getWeightRealSpeed());
        assertEquals("MODE", snapshot.getSources().get("weightRealSpeed"));
        assertEquals(BigDecimal.valueOf(0.20), snapshot.getMaxAdjustRatio());
        assertEquals(BigDecimal.valueOf(0.70), snapshot.getLastDifficulty());
        assertEquals(BigDecimal.valueOf(0.40), snapshot.getInitDifficulty());
        assertEquals(BigDecimal.valueOf(420), snapshot.getMaxReferenceSpeed());
        assertEquals(BigDecimal.valueOf(300), snapshot.getRefPeakSpeed());
        assertEquals(BigDecimal.valueOf(2.6), snapshot.getMaxSpeed());
        assertEquals(12, snapshot.getMaxStrLength());
        assertEquals("PLATFORM", snapshot.getSources().get("modelConstant"));
        assertEquals("PLATFORM", snapshot.getSources().get("monsterBounds"));
    }

    @Test
    void missingModeRowFallsBackToEntityDefaults() {
        when(modelInitParamsRepository.findByGameMode(GameMode.WORD_SOURCE.name())).thenReturn(List.of());
        when(modelConstantRepository.findAll()).thenReturn(List.of());
        when(monsterCommoConfigService.getBounds()).thenReturn(null);

        ModelConfigSnapshot snapshot = service.resolve(null, GameMode.WORD_SOURCE);

        assertEquals(BigDecimal.valueOf(0.30), snapshot.getInitDifficulty());
        assertEquals(BigDecimal.valueOf(0.35), snapshot.getWeightRealAccuracy());
        assertEquals(BigDecimal.valueOf(0.30), snapshot.getMaxAdjustRatio());
        assertNull(snapshot.getLastDifficulty());
        assertNull(snapshot.getMaxReferenceSpeed());
        assertNull(snapshot.getMaxSpeed());
        assertEquals("DEFAULT", snapshot.getSources().get("initDifficulty"));
        assertEquals("DEFAULT", snapshot.getSources().get("weightRealAccuracy"));
        assertEquals("DEFAULT", snapshot.getSources().get("lastDifficulty"));
        assertEquals("DEFAULT", snapshot.getSources().get("modelConstant"));
        verify(userModelParamsRepository, never()).findByUserIdAndGameMode(null, GameMode.WORD_SOURCE.name());
    }

    @Test
    void modeRowWithNullWeightDoesNotSilentlyUseDefault() {
        ModelInitParams mode = new ModelInitParams();
        mode.setInitDifficulty(null);
        mode.setWeightRealAccuracy(null);
        when(modelInitParamsRepository.findByGameMode(GameMode.LIMIT_TIME.name())).thenReturn(List.of(mode));
        when(modelConstantRepository.findAll()).thenReturn(List.of());

        ModelConfigSnapshot snapshot = service.resolve(9, GameMode.LIMIT_TIME);

        // 中间层显式为 NULL 时保持 NULL，交给难度引擎按规则默认值处理，避免改变历史行为。
        assertNull(snapshot.getInitDifficulty());
        assertEquals(BigDecimal.valueOf(0.35), snapshot.getWeightRealAccuracy());
        assertEquals("DEFAULT", snapshot.getSources().get("weightRealAccuracy"));
        assertEquals("DEFAULT", snapshot.getSources().get("initDifficulty"));
    }
}
