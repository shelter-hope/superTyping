package com.typinggame.game.domain.record.dto;

import java.math.BigDecimal;
import java.util.Date;

/** 对局记录对外视图（公开 API 出站，非 JPA 实体）。 */
public record GameRecordView(
        Integer recordId,
        Integer userId,
        String gameMode,
        String selectedChars,
        Integer roundNum,
        Integer totalScore,
        Integer totalChars,
        Integer correctChars,
        BigDecimal avgSpeed,
        BigDecimal peakSpeed,
        BigDecimal avgAccuracy,
        BigDecimal peakAccuracy,
        Integer gameDuration,
        Long sessionId,
        Long lastRoundId,
        BigDecimal accuracyRatio,
        Long gameDurationMs,
        Integer dataVersion,
        Date createTime
) {
}
