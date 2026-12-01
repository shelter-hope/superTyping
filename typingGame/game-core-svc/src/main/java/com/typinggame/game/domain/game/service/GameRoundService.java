package com.typinggame.game.domain.game.service;

import com.typinggame.dto.game.GameRoundCompleteDTO;
import com.typinggame.dto.game.GameRoundCompleteResultDTO;

/**
 * 领域服务接口。
 */
public interface GameRoundService {
    GameRoundCompleteResultDTO completeRound(Integer userId, GameRoundCompleteDTO request);
}
