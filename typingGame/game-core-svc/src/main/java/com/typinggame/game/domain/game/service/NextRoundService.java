package com.typinggame.game.domain.game.service;

import com.typinggame.dto.game.NextRoundResponseDTO;

import java.util.List;

/**
 * 逐轮出题用例：难度投射、词源生成、怪物构建与（无尽自适应模式的）代际演化。
 */
public interface NextRoundService {
    NextRoundResponseDTO getNextRound(Integer userId, int roundNum, String gameMode,
                                      List<Integer> customDictIds, List<Integer> systemDictIds);

    NextRoundResponseDTO getNextRound(Integer userId, Long sessionId, int roundNum, String gameMode,
                                      List<Integer> customDictIds, List<Integer> systemDictIds);
}
