package com.typinggame.game.domain.stats.service;

import com.typinggame.dto.stats.CharacterStatsBatchUpdateDTO;
import com.typinggame.game.domain.stats.entity.CharacterStats;

import java.util.List;

/**
 * 领域服务接口。
 */
public interface CharacterStatsService {
    void batchUpdate(Integer userId, CharacterStatsBatchUpdateDTO batchDTO);

    List<CharacterStats> getUserStats(Integer userId);

    List<CharacterStats> getWeakChars(Integer userId, int limit);

    List<CharacterStats> getLowAccuracyChars(Integer userId, int limit);
}
