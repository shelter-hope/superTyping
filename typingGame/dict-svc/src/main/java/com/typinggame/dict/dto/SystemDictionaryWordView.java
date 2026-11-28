package com.typinggame.dict.dto;

import java.math.BigDecimal;

/** 系统词库单词对外视图。 */
public record SystemDictionaryWordView(
        Integer wordId,
        Integer dictId,
        String word,
        Integer totalCount,
        Integer errorCount,
        Integer difficultyLevel,
        BigDecimal errorRate,
        Long userAvgInputTime,
        BigDecimal frequency
) {
}
