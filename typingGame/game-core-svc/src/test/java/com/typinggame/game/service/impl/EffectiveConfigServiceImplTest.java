package com.typinggame.game.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.dto.game.EffectiveGameConfigDTO;
import com.typinggame.enums.GameMode;
import com.typinggame.game.domain.game.entity.SystemGameModeConfig;
import com.typinggame.game.domain.game.entity.UserGameModeConfig;
import com.typinggame.game.domain.game.repository.GameModeConfigRepository;
import com.typinggame.game.domain.game.repository.UserGameModeConfigRepository;
import com.typinggame.game.domain.game.service.CharacterConfigService;
import com.typinggame.game.domain.game.service.rule.DifficultyRule;
import com.typinggame.game.domain.game.service.rule.RuleConfigProvider;
import com.typinggame.game.domain.model.service.ModelConfigService;
import com.typinggame.game.domain.model.service.ModelConfigSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 生效配置统一读取护栏：用户 → 模式 → 默认的优先级、来源标注与脏 JSON 降级。
 */
class EffectiveConfigServiceImplTest {

    private final ModelConfigService modelConfigService = mock(ModelConfigService.class);
    private final CharacterConfigService characterConfigService = mock(CharacterConfigService.class);
    private final GameModeConfigRepository gameModeConfigRepository = mock(GameModeConfigRepository.class);
    private final UserGameModeConfigRepository userGameModeConfigRepository = mock(UserGameModeConfigRepository.class);
    private final RuleConfigProvider ruleConfigProvider = mock(RuleConfigProvider.class);
    private EffectiveConfigServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new EffectiveConfigServiceImpl(modelConfigService, characterConfigService,
                gameModeConfigRepository, userGameModeConfigRepository, ruleConfigProvider, new ObjectMapper());
        Map<String, String> modelSources = new LinkedHashMap<>();
        modelSources.put("initDifficulty", "MODE");
        modelSources.put("lastDifficulty", "USER");
        ModelConfigSnapshot snapshot = ModelConfigSnapshot.builder()
                .initDifficulty(BigDecimal.valueOf(0.4))
                .lastDifficulty(BigDecimal.valueOf(0.7))
                .sources(modelSources)
                .build();
        when(modelConfigService.resolve(7, GameMode.ENDLESS_ADAPT)).thenReturn(snapshot);
        when(modelConfigService.resolve(null, GameMode.ENDLESS_ADAPT)).thenReturn(snapshot);
        when(characterConfigService.resolveCharTypes(7, GameMode.ENDLESS_ADAPT)).thenReturn(List.of("lower", "upper"));
        when(characterConfigService.resolveCharTypes(null, GameMode.ENDLESS_ADAPT)).thenReturn(List.of("lower"));
        DifficultyRule rule = new DifficultyRule();
        rule.setTargetAccuracy(0.86);
        when(ruleConfigProvider.difficultyFor(7)).thenReturn(rule);
        when(ruleConfigProvider.difficultyFor(null)).thenReturn(rule);
        when(ruleConfigProvider.difficultyVersionFor(7)).thenReturn(3);
        when(ruleConfigProvider.difficultyVersionFor(null)).thenReturn(1);
        when(ruleConfigProvider.geneticVersionFor(7)).thenReturn(2);
        when(ruleConfigProvider.geneticVersionFor(null)).thenReturn(1);
    }

    @Test
    void userModeConfigOverridesModeLayer() {
        SystemGameModeConfig mode = new SystemGameModeConfig();
        mode.setMode_k0(BigDecimal.valueOf(0.55));
        mode.setMonster_init_num(4);
        mode.setMonster_type_pro("{\"NORMAL\":0.6,\"SMART\":0.4}");
        UserGameModeConfig user = new UserGameModeConfig();
        user.setMonsterInitNum(6);
        user.setMonsterTypePro("{\"ATTACKER\":0.3,\"EVASIVE\":0.7}");
        when(gameModeConfigRepository.findByModeName(GameMode.ENDLESS_ADAPT.name())).thenReturn(Optional.of(mode));
        when(userGameModeConfigRepository.findByUserIdAndModeName(7, GameMode.ENDLESS_ADAPT.name()))
                .thenReturn(Optional.of(user));

        EffectiveGameConfigDTO view = service.resolve(7, "endless");

        assertEquals("endless", view.getGameMode());
        assertEquals(List.of("lower", "upper"), view.getCharTypes());
        assertEquals(6, view.getMonsterInitNum());
        assertEquals(new BigDecimal("0.3"), view.getMonsterTypePro().get("ATTACKER"));
        assertEquals(BigDecimal.valueOf(0.55), view.getModeK0());
        assertEquals(BigDecimal.valueOf(0.4), view.getModel().getInitDifficulty());
        assertEquals(3, view.getDifficultyVersion());
        assertEquals(2, view.getGeneticVersion());
        assertEquals(BigDecimal.valueOf(0.86), view.getTargetAccuracy());
        assertEquals("USER", view.getSources().get("monsterInitNum"));
        assertEquals("USER", view.getSources().get("monsterTypePro"));
        assertEquals("MODE", view.getSources().get("modeK0"));
        assertEquals("USER", view.getSources().get("charTypes"));
        assertEquals("MODE", view.getSources().get("initDifficulty"));
    }

    @Test
    void fallsBackToModeThenDefault() {
        SystemGameModeConfig mode = new SystemGameModeConfig();
        mode.setMonster_init_num(4);
        mode.setMonster_type_pro("{\"NORMAL\":1.0}");
        when(gameModeConfigRepository.findByModeName(GameMode.ENDLESS_ADAPT.name())).thenReturn(Optional.of(mode));
        when(userGameModeConfigRepository.findByUserIdAndModeName(7, GameMode.ENDLESS_ADAPT.name()))
                .thenReturn(Optional.empty());

        EffectiveGameConfigDTO view = service.resolve(7, "endless");

        assertEquals(4, view.getMonsterInitNum());
        assertEquals(new BigDecimal("1.0"), view.getMonsterTypePro().get("NORMAL"));
        assertEquals("MODE", view.getSources().get("monsterInitNum"));
        assertEquals("MODE", view.getSources().get("monsterTypePro"));
        assertNull(view.getModeK0());
        assertEquals("DEFAULT", view.getSources().get("modeK0"));
    }

    @Test
    void noModeConfigUsesBuiltInDefaults() {
        when(gameModeConfigRepository.findByModeName(GameMode.ENDLESS_ADAPT.name())).thenReturn(Optional.empty());

        EffectiveGameConfigDTO view = service.resolve(null, "endless");

        assertEquals(3, view.getMonsterInitNum());
        assertEquals(Map.of(), view.getMonsterTypePro());
        assertNull(view.getModeK0());
        assertEquals("DEFAULT", view.getSources().get("monsterInitNum"));
        assertEquals("DEFAULT", view.getSources().get("monsterTypePro"));
        assertEquals(1, view.getDifficultyVersion());
    }

    @Test
    void brokenUserJsonFallsBackToModeWithoutThrowing() {
        SystemGameModeConfig mode = new SystemGameModeConfig();
        mode.setMonster_type_pro("{\"SMART\":0.2}");
        UserGameModeConfig user = new UserGameModeConfig();
        user.setMonsterTypePro("{not-json");
        when(gameModeConfigRepository.findByModeName(GameMode.ENDLESS_ADAPT.name())).thenReturn(Optional.of(mode));
        when(userGameModeConfigRepository.findByUserIdAndModeName(7, GameMode.ENDLESS_ADAPT.name()))
                .thenReturn(Optional.of(user));

        EffectiveGameConfigDTO view = service.resolve(7, "endless");

        assertEquals(new BigDecimal("0.2"), view.getMonsterTypePro().get("SMART"));
        assertEquals("MODE", view.getSources().get("monsterTypePro"));
    }
}
