package com.typinggame.game.domain.game.service;

import com.typinggame.dto.game.GameCharTypeConfigDTO;
import com.typinggame.dto.game.GameCharTypeConfigUpdateDTO;
import com.typinggame.enums.GameMode;

import java.util.List;

/**
 * 字符类型配置用例：读取/更新用户在各模式下的字符集，并向推荐、出题用例提供已解析的字符类型列表。
 */
public interface CharacterConfigService {
    GameCharTypeConfigDTO getCharTypes(Integer userId, String gameMode);

    boolean updateCharTypes(Integer userId, GameCharTypeConfigUpdateDTO request);

    /** 供同域其他用例读取已归一化的字符类型，避免重复解析配置串。 */
    List<String> resolveCharTypes(Integer userId, GameMode mode);
}
