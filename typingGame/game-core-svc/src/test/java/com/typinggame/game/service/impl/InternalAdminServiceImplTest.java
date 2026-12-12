package com.typinggame.game.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.game.domain.game.entity.SystemMonsterConfig;
import com.typinggame.game.service.admin.ConfigAdminService;
import com.typinggame.game.domain.stats.service.admin.ConfusionAdminService;
import com.typinggame.game.domain.leaderboard.service.admin.LeaderboardAdminService;
import com.typinggame.game.domain.record.service.admin.RecordAdminService;
import com.typinggame.game.domain.stats.service.CharacterStatsService;
import com.typinggame.game.domain.game.service.MonsterDataService;
import com.typinggame.game.domain.game.service.StringParentService;
import com.typinggame.game.domain.game.service.admin.RuleAdminService;
import com.typinggame.game.domain.stats.repository.KeyConfusionRepository;
import com.typinggame.game.domain.leaderboard.repository.GameLeaderboardEntryRepository;
import com.typinggame.game.domain.game.repository.GameModeConfigRepository;
import com.typinggame.game.domain.record.repository.GameRecordRepository;
import com.typinggame.game.domain.model.repository.ModelConstantRepository;
import com.typinggame.game.domain.model.repository.ModelInitParamsRepository;
import com.typinggame.game.domain.game.repository.SystemMonsterCommoConfigRepository;
import com.typinggame.game.domain.game.repository.SystemMonsterConfigRepository;
import com.typinggame.game.domain.game.repository.SystemMonsterTypeConfigRepository;
import com.typinggame.game.domain.game.repository.SystemParamRepository;
import com.typinggame.game.domain.model.repository.UserModelAdaptLogRepository;
import com.typinggame.game.domain.game.repository.UserGameModeConfigRepository;
import com.typinggame.game.domain.model.repository.UserModelParamsRepository;
import com.typinggame.game.domain.game.repository.UserMonsterConfigRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InternalAdminServiceImplTest {

    private static final String MOVEMENT = "admin.movement_rules";

    private SystemParamRepository systemParamRepository;
    private SystemMonsterConfigRepository monsterConfigRepository;
    private InternalAdminServiceImpl service;

    @BeforeEach
    void setUp() {
        systemParamRepository = mock(SystemParamRepository.class);
        monsterConfigRepository = mock(SystemMonsterConfigRepository.class);
        ObjectMapper objectMapper = new ObjectMapper();
        RecordAdminService records = new RecordAdminService(
                mock(GameRecordRepository.class), mock(MonsterDataService.class),
                mock(CharacterStatsService.class), mock(StringParentService.class), objectMapper);
        ConfigAdminService configs = new ConfigAdminService(
                systemParamRepository, mock(SystemMonsterTypeConfigRepository.class),
                mock(SystemMonsterCommoConfigRepository.class), monsterConfigRepository,
                mock(ModelConstantRepository.class), mock(ModelInitParamsRepository.class),
                mock(GameModeConfigRepository.class), mock(UserModelAdaptLogRepository.class),
                mock(UserGameModeConfigRepository.class), mock(UserMonsterConfigRepository.class),
                mock(UserModelParamsRepository.class), objectMapper);
        RuleAdminService rules = new RuleAdminService(systemParamRepository, objectMapper);
        LeaderboardAdminService leaderboard = new LeaderboardAdminService(mock(GameLeaderboardEntryRepository.class), records);
        service = new InternalAdminServiceImpl(records, configs, rules, leaderboard,
                new ConfusionAdminService(mock(KeyConfusionRepository.class)));
    }

    @Test
    void returnsDefaultsWhenRuleNotStored() {
        when(systemParamRepository.findByParamName(MOVEMENT)).thenReturn(Optional.empty());

        Map<String, Object> rules = service.getRules("movement-rules");

        assertEquals(0.8, rules.get("minSpeed"));
        assertEquals(3.0, rules.get("maxSpeed"));
    }

    @Test
    void savedRulesAreDeprecatedAndRejected() {
        BusinessException error = assertThrows(BusinessException.class,
                () -> service.saveRules("movement-rules", Map.of("minSpeed", 1.5, "maxSpeed", 2.5)));

        assertEquals(409, error.getCode());
        assertTrue(error.getMessage().contains("怪物配置"));
        verify(systemParamRepository, never()).save(any());
    }

    @Test
    void unknownRuleKeyIsNotFound() {
        BusinessException error = assertThrows(BusinessException.class,
                () -> service.getRules("unknown-rule"));
        assertEquals(404, error.getCode());
    }

    @Test
    void updatesMonsterConfigFields() {
        SystemMonsterConfig config = new SystemMonsterConfig();
        config.setType("NORMAL");
        when(monsterConfigRepository.findByType("NORMAL")).thenReturn(Optional.of(config));

        service.updateMonsterConfig("NORMAL", Map.of("score", 12, "initSpeed", 1.2, "initStrLength", 4));

        assertEquals(12, config.getScore());
        assertEquals(1.2, config.getInitSpeed());
        assertEquals(4, config.getInitStrLength());
        verify(monsterConfigRepository).save(config);
    }
}
