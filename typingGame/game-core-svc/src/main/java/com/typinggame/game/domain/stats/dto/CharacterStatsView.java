package com.typinggame.game.domain.stats.dto;

import java.math.BigDecimal;
import java.util.Date;

/** 字符统计对外视图（公开 API 出站）。 */
public record CharacterStatsView(
        Integer statId,
        Integer userId,
        String charValue,
        String charType,
        Integer totalAttempts,
        Integer correctAttempts,
        Integer errorCount,
        BigDecimal averageAccuracy,
        BigDecimal recentAccuracy,
        Date updateTime
) {
}
