package com.typinggame.game.domain.game.service.impl;

import com.typinggame.dto.game.GameCharTypeConfigDTO;
import com.typinggame.dto.game.GameCharTypeConfigUpdateDTO;
import com.typinggame.enums.GameMode;
import com.typinggame.game.domain.game.entity.GameCharTypeConfig;
import com.typinggame.game.domain.game.entity.SystemGameModeConfig;
import com.typinggame.game.domain.game.repository.GameCharTypeConfigRepository;
import com.typinggame.game.domain.game.repository.GameModeConfigRepository;
import com.typinggame.game.domain.game.service.CharacterConfigService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 字符类型配置用例实现：默认值、归一化与校验都收敛在这里；
 * 推荐与出题只经 {@link #resolveCharTypes(Integer, GameMode)} 读取结果，不直接碰配置仓储。
 */
@Service
public class CharacterConfigServiceImpl implements CharacterConfigService {

    private static final String DEFAULT_CHAR_TYPES = "lower,upper,number,punct";
    private static final Set<String> ALLOWED_CHAR_TYPES =
            Set.of("lower", "upper", "number", "punct", "operator", "chinese", "special");

    private final GameModeConfigRepository gameModeConfigRepository;
    private final GameCharTypeConfigRepository charTypeConfigRepository;

    public CharacterConfigServiceImpl(GameModeConfigRepository gameModeConfigRepository,
                                      GameCharTypeConfigRepository charTypeConfigRepository) {
        this.gameModeConfigRepository = gameModeConfigRepository;
        this.charTypeConfigRepository = charTypeConfigRepository;
    }

    @Override
    public GameCharTypeConfigDTO getCharTypes(Integer userId, String gameMode) {
        GameMode mode = GameMode.fromClientMode(gameMode);
        String charType = resolveCharTypeConfig(userId, mode).getCharType();
        return GameCharTypeConfigDTO.builder()
                .gameMode(mode.toClientMode())
                .charType(charType)
                .charTypes(parseCharTypes(charType))
                .build();
    }

    @Override
    @Transactional
    public boolean updateCharTypes(Integer userId, GameCharTypeConfigUpdateDTO request) {
        GameMode mode = GameMode.fromClientMode(request == null ? null : request.getGameMode());
        String normalized = normalizeCharTypes(request);
        GameCharTypeConfig config = resolveCharTypeConfig(userId, mode);
        config.setCharType(normalized);
        config.setUpdateTime(new Date());
        charTypeConfigRepository.save(config);
        return true;
    }

    @Override
    public List<String> resolveCharTypes(Integer userId, GameMode mode) {
        return parseCharTypes(resolveCharTypeConfig(userId, mode).getCharType());
    }

    private GameCharTypeConfig resolveCharTypeConfig(Integer userId, GameMode mode) {
        SystemGameModeConfig modeConfig = gameModeConfigRepository.findByModeName(mode.name()).orElse(null);
        Integer gameModeId = modeConfig == null ? null : modeConfig.getId();
        if (gameModeId != null) {
            return charTypeConfigRepository.findByUserIdAndGameModeId(userId, gameModeId)
                    .orElseGet(() -> createDefaultCharTypeConfig(userId, gameModeId));
        }
        GameCharTypeConfig fallback = new GameCharTypeConfig();
        fallback.setUserId(userId);
        fallback.setCharType(DEFAULT_CHAR_TYPES);
        return fallback;
    }

    private GameCharTypeConfig createDefaultCharTypeConfig(Integer userId, Integer gameModeId) {
        Date now = new Date();
        GameCharTypeConfig config = new GameCharTypeConfig();
        config.setUserId(userId);
        config.setGameModeId(gameModeId);
        config.setCharType(DEFAULT_CHAR_TYPES);
        config.setCreateTime(now);
        config.setUpdateTime(now);
        return charTypeConfigRepository.save(config);
    }

    private String normalizeCharTypes(GameCharTypeConfigUpdateDTO request) {
        List<String> source = request == null ? Collections.emptyList() : request.getCharTypes();
        if (source == null || source.isEmpty()) {
            source = parseCharTypes(request == null ? null : request.getCharType());
        }
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        for (String item : source) {
            if (item == null) {
                continue;
            }
            String type = item.trim().toLowerCase();
            if (!ALLOWED_CHAR_TYPES.contains(type)) {
                throw new IllegalArgumentException("不支持的字符类型: " + item);
            }
            normalized.add(type);
        }
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("至少选择一种字符类型");
        }
        return String.join(",", normalized);
    }

    private List<String> parseCharTypes(String value) {
        if (value == null || value.isBlank()) {
            return Collections.emptyList();
        }
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (String item : value.split(",")) {
            String trimmed = item.trim().toLowerCase();
            if (!trimmed.isEmpty()) {
                set.add(trimmed);
            }
        }
        return new ArrayList<>(set);
    }
}
