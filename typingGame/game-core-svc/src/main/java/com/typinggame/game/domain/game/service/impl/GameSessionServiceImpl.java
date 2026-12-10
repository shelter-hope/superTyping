package com.typinggame.game.domain.game.service.impl;

import com.typinggame.dto.game.GameSessionCreateDTO;
import com.typinggame.dto.game.GameSessionDTO;
import com.typinggame.enums.GameMode;
import com.typinggame.game.domain.game.entity.GameSession;
import com.typinggame.game.domain.game.repository.GameSessionRepository;
import com.typinggame.game.domain.game.service.GameSessionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;

/**
 * 对局会话用例实现：只负责会话登记；轮次计划与推荐不在此处。
 */
@Service
public class GameSessionServiceImpl implements GameSessionService {

    private final GameSessionRepository gameSessionRepository;

    public GameSessionServiceImpl(GameSessionRepository gameSessionRepository) {
        this.gameSessionRepository = gameSessionRepository;
    }

    @Override
    @Transactional
    public GameSessionDTO createSession(Integer userId, GameSessionCreateDTO request) {
        GameMode mode = GameMode.fromClientMode(request == null ? null : request.getGameMode());
        Date now = new Date();
        GameSession session = new GameSession();
        session.setUserId(userId);
        session.setGameMode(mode.name());
        session.setStatus("RUNNING");
        session.setCurrentRound(1);
        session.setStartTime(now);
        session.setCreatedAt(now);
        session.setUpdatedAt(now);
        session = gameSessionRepository.save(session);
        return GameSessionDTO.builder().sessionId(session.getSessionId()).gameMode(mode.toClientMode())
                .status(session.getStatus()).currentRound(session.getCurrentRound()).build();
    }
}
