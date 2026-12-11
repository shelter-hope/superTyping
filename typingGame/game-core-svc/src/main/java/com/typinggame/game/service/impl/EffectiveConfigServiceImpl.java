package com.typinggame.game.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.dto.game.EffectiveGameConfigDTO;
import com.typinggame.dto.game.EffectiveModelConfigDTO;
import com.typinggame.enums.GameMode;
import com.typinggame.game.domain.game.entity.SystemGameModeConfig;
import com.typinggame.game.domain.game.entity.UserGameModeConfig;
import com.typinggame.game.domain.game.repository.GameModeConfigRepository;
import com.typinggame.game.domain.game.repository.UserGameModeConfigRepository;
import com.typinggame.game.domain.game.service.CharacterConfigService;
import com.typinggame.game.domain.game.service.rule.RuleConfigProvider;
import com.typinggame.game.domain.model.service.ModelConfigService;
import com.typinggame.game.domain.model.service.ModelConfigSnapshot;
import com.typinggame.game.service.EffectiveConfigService;
import com.typinggame.game.support.config.ConfigLayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 生效配置统一读取实现：按「用户 → 模式 → 平台 → 内置默认」合并并标注来源。
 *
 * <p>不缓存配置本体：配置读少写更少，逐次读库可避免多实例缓存不一致；
 * 规则缓存仍由 {@code RuleConfigService} 的 Redis 广播负责失效。
 * 字符类型沿用 {@link CharacterConfigService#resolveCharTypes}，首次读取可能落一条默认配置。
 */
@Service
public class EffectiveConfigServiceImpl implements EffectiveConfigService {

    private static final Logger log = LoggerFactory.getLogger(EffectiveConfigServiceImpl.class);
    private static final int DEFAULT_MONSTER_INIT_NUM = 3;

    private final ModelConfigService modelConfigService;
    private final CharacterConfigService characterConfigService;
    private final GameModeConfigRepository gameModeConfigRepository;
    private final UserGameModeConfigRepository userGameModeConfigRepository;
    private final RuleConfigProvider ruleConfigProvider;
    private final ObjectMapper objectMapper;

    public EffectiveConfigServiceImpl(ModelConfigService modelConfigService,
                                      CharacterConfigService characterConfigService,
                                      GameModeConfigRepository gameModeConfigRepository,
                                      UserGameModeConfigRepository userGameModeConfigRepository,
                                      RuleConfigProvider ruleConfigProvider,
                                      ObjectMapper objectMapper) {
        this.modelConfigService = modelConfigService;
        this.characterConfigService = characterConfigService;
        this.gameModeConfigRepository = gameModeConfigRepository;
        this.userGameModeConfigRepository = userGameModeConfigRepository;
        this.ruleConfigProvider = ruleConfigProvider;
        this.objectMapper = objectMapper;
    }

    @Override
    public EffectiveGameConfigDTO resolve(Integer userId, String gameMode) {
        GameMode mode = GameMode.fromClientMode(gameMode);
        SystemGameModeConfig modeConfig = gameModeConfigRepository.findByModeName(mode.name()).orElse(null);
        UserGameModeConfig userConfig = userId == null ? null
                : userGameModeConfigRepository.findByUserIdAndModeName(userId, mode.name()).orElse(null);
        ModelConfigSnapshot model = modelConfigService.resolve(userId, mode);

        Map<String, String> sources = new LinkedHashMap<>(model.getSources() == null ? Map.of() : model.getSources());
        int monsterInitNum = resolveMonsterInitNum(userConfig, modeConfig, sources);
        Map<String, BigDecimal> monsterTypePro = resolveMonsterTypePro(userConfig, modeConfig, sources, userId, mode);
        recordSource("charTypes", ConfigLayer.USER, sources);
        recordSource("modeK0", modeConfig == null || modeConfig.getMode_k0() == null
                ? ConfigLayer.DEFAULT : ConfigLayer.MODE, sources);

        return EffectiveGameConfigDTO.builder()
                .gameMode(mode.toClientMode())
                .charTypes(characterConfigService.resolveCharTypes(userId, mode))
                .monsterInitNum(monsterInitNum)
                .monsterTypePro(monsterTypePro)
                .modeK0(modeConfig == null ? null : modeConfig.getMode_k0())
                .model(toModelView(model))
                .sources(sources)
                .difficultyVersion(ruleConfigProvider.difficultyVersionFor(userId))
                .geneticVersion(ruleConfigProvider.geneticVersionFor(userId))
                .targetAccuracy(BigDecimal.valueOf(ruleConfigProvider.difficultyFor(userId).getTargetAccuracy()))
                .build();
    }

    private int resolveMonsterInitNum(UserGameModeConfig userConfig, SystemGameModeConfig modeConfig,
                                      Map<String, String> sources) {
        if (userConfig != null && userConfig.getMonsterInitNum() != null) {
            recordSource("monsterInitNum", ConfigLayer.USER, sources);
            return userConfig.getMonsterInitNum();
        }
        if (modeConfig != null && modeConfig.getMonster_init_num() != null) {
            recordSource("monsterInitNum", ConfigLayer.MODE, sources);
            return modeConfig.getMonster_init_num();
        }
        recordSource("monsterInitNum", ConfigLayer.DEFAULT, sources);
        return DEFAULT_MONSTER_INIT_NUM;
    }

    private Map<String, BigDecimal> resolveMonsterTypePro(UserGameModeConfig userConfig,
                                                          SystemGameModeConfig modeConfig,
                                                          Map<String, String> sources,
                                                          Integer userId, GameMode mode) {
        if (userConfig != null && userConfig.getMonsterTypePro() != null
                && !userConfig.getMonsterTypePro().isBlank()) {
            Map<String, BigDecimal> parsed = parseTypePro(userConfig.getMonsterTypePro(), userId, mode, ConfigLayer.USER);
            if (!parsed.isEmpty()) {
                recordSource("monsterTypePro", ConfigLayer.USER, sources);
                return parsed;
            }
        }
        if (modeConfig != null && modeConfig.getMonster_type_pro() != null
                && !modeConfig.getMonster_type_pro().isBlank()) {
            Map<String, BigDecimal> parsed = parseTypePro(modeConfig.getMonster_type_pro(), userId, mode, ConfigLayer.MODE);
            if (!parsed.isEmpty()) {
                recordSource("monsterTypePro", ConfigLayer.MODE, sources);
                return parsed;
            }
        }
        recordSource("monsterTypePro", ConfigLayer.DEFAULT, sources);
        return Map.of();
    }

    /** 占比 JSON 损坏时降级为空配置并告警，不能因为一条脏配置让排查接口 500。 */
    private Map<String, BigDecimal> parseTypePro(String raw, Integer userId, GameMode mode, ConfigLayer layer) {
        try {
            Map<String, BigDecimal> parsed = objectMapper.readValue(raw, new TypeReference<Map<String, BigDecimal>>() {
            });
            return parsed == null ? Map.of() : parsed;
        } catch (Exception exception) {
            log.warn("monster type proportion ignored layer={} userId={} mode={} reason={}",
                    layer, userId, mode, exception.getMessage());
            return Map.of();
        }
    }

    private EffectiveModelConfigDTO toModelView(ModelConfigSnapshot snapshot) {
        return EffectiveModelConfigDTO.builder()
                .initDifficulty(snapshot.getInitDifficulty())
                .lastDifficulty(snapshot.getLastDifficulty())
                .lastAdjustTime(snapshot.getLastAdjustTime())
                .maxAdjustRatio(snapshot.getMaxAdjustRatio())
                .smoothAdjustCoeff(snapshot.getSmoothAdjustCoeff())
                .consecutiveMismatchRound(snapshot.getConsecutiveMismatchRound())
                .fatigueBufferFlag(snapshot.getFatigueBufferFlag())
                .progressSpeedFlag(snapshot.getProgressSpeedFlag())
                .rollbackFlag(snapshot.getRollbackFlag())
                .weightRealAccuracy(snapshot.getWeightRealAccuracy())
                .weightRealSpeed(snapshot.getWeightRealSpeed())
                .weightCharErrorRate(snapshot.getWeightCharErrorRate())
                .weightHistoryAccuracy(snapshot.getWeightHistoryAccuracy())
                .weightHistoryPeakSpeed(snapshot.getWeightHistoryPeakSpeed())
                .weightErrorCharRatio(snapshot.getWeightErrorCharRatio())
                .weightCurrentRound(snapshot.getWeightCurrentRound())
                .maxReferenceSpeed(snapshot.getMaxReferenceSpeed())
                .refPeakSpeed(snapshot.getRefPeakSpeed())
                .minSpeed(snapshot.getMinSpeed())
                .maxSpeed(snapshot.getMaxSpeed())
                .minStrLength(snapshot.getMinStrLength())
                .maxStrLength(snapshot.getMaxStrLength())
                .build();
    }

    private void recordSource(String field, ConfigLayer layer, Map<String, String> sources) {
        sources.put(field, layer.name());
    }
}
