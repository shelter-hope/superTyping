package com.typinggame.game.domain.game.service;

import com.typinggame.dto.game.GameRecommendDTO;

/**
 * 赛前推荐用例：聚合训练建议、难度投射与词源预览。
 */
public interface RecommendationService {
    GameRecommendDTO getRecommend(Integer userId, String gameMode);
}
