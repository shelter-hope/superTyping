package com.typinggame.game.domain.game.service.impl;

import com.typinggame.game.domain.game.entity.GameRound;
import com.typinggame.game.domain.game.repository.GameRoundRepository;
import com.typinggame.game.domain.game.service.GameRoundQueryService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/**
 * 已结算轮次只读实现：仅暴露最终难度一个字段，避免把整轮实体泄漏给其他域。
 */
@Service
public class GameRoundQueryServiceImpl implements GameRoundQueryService {

    private final GameRoundRepository gameRoundRepository;

    public GameRoundQueryServiceImpl(GameRoundRepository gameRoundRepository) {
        this.gameRoundRepository = gameRoundRepository;
    }

    @Override
    public BigDecimal findDifficultyAfter(Long roundId) {
        GameRound round = gameRoundRepository.findById(roundId).orElse(null);
        return round == null ? null : round.getDifficultyAfter();
    }
}
