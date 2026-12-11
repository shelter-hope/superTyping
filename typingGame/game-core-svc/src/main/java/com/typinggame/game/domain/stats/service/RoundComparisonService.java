package com.typinggame.game.domain.stats.service;

import com.typinggame.dto.stats.RoundComparisonDTO;

/**
 * 单局复盘对比：本局 vs 本人同模式历史 vs 准确率相近的同水平玩家。
 */
public interface RoundComparisonService {

    /**
     * 读取指定对局的对比数据。
     * 仅允许本人对局；对局不存在返回 404，非本人返回 403。
     */
    RoundComparisonDTO getComparison(Integer userId, Integer recordId);
}
