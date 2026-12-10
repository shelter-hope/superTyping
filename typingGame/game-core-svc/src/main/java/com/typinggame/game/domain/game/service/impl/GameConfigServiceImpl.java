package com.typinggame.game.domain.game.service.impl;

import com.typinggame.dto.game.GameCharTypeConfigDTO;
import com.typinggame.dto.game.GameCharTypeConfigUpdateDTO;
import com.typinggame.dto.game.GameRecommendDTO;
import com.typinggame.dto.game.GameSessionCreateDTO;
import com.typinggame.dto.game.GameSessionDTO;
import com.typinggame.dto.game.NextRoundResponseDTO;
import com.typinggame.game.domain.game.service.CharacterConfigService;
import com.typinggame.game.domain.game.service.GameConfigService;
import com.typinggame.game.domain.game.service.GameSessionService;
import com.typinggame.game.domain.game.service.NextRoundService;
import com.typinggame.game.domain.game.service.RecommendationService;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 对局配置门面：仅做用例转发，保持 Controller 与既有接口不变。
 * 字符配置、推荐、出题、会话生命周期分别由独立用例类承担，避免单类同时演进四套规则。
 */
@Service
public class GameConfigServiceImpl implements GameConfigService {

    private final CharacterConfigService characterConfigService;
    private final RecommendationService recommendationService;
    private final NextRoundService nextRoundService;
    private final GameSessionService gameSessionService;

    public GameConfigServiceImpl(CharacterConfigService characterConfigService,
                                 RecommendationService recommendationService,
                                 NextRoundService nextRoundService,
                                 GameSessionService gameSessionService) {
        this.characterConfigService = characterConfigService;
        this.recommendationService = recommendationService;
        this.nextRoundService = nextRoundService;
        this.gameSessionService = gameSessionService;
    }

    @Override
    public GameCharTypeConfigDTO getCharTypes(Integer userId, String gameMode) {
        return characterConfigService.getCharTypes(userId, gameMode);
    }

    @Override
    public boolean updateCharTypes(Integer userId, GameCharTypeConfigUpdateDTO request) {
        return characterConfigService.updateCharTypes(userId, request);
    }

    @Override
    public GameRecommendDTO getRecommend(Integer userId, String gameMode) {
        return recommendationService.getRecommend(userId, gameMode);
    }

    @Override
    public NextRoundResponseDTO getNextRound(Integer userId, int roundNum, String gameMode,
                                             List<Integer> customDictIds, List<Integer> systemDictIds) {
        return nextRoundService.getNextRound(userId, roundNum, gameMode, customDictIds, systemDictIds);
    }

    @Override
    public NextRoundResponseDTO getNextRound(Integer userId, Long sessionId, int roundNum, String gameMode,
                                             List<Integer> customDictIds, List<Integer> systemDictIds) {
        return nextRoundService.getNextRound(userId, sessionId, roundNum, gameMode, customDictIds, systemDictIds);
    }

    @Override
    public GameSessionDTO createSession(Integer userId, GameSessionCreateDTO request) {
        return gameSessionService.createSession(userId, request);
    }
}
