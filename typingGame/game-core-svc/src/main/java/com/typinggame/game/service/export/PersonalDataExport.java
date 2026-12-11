package com.typinggame.game.service.export;

import java.math.BigDecimal;
import java.util.List;

/**
 * 个人训练数据导出结构。schemaVersion=1 起字段只增不改语义，供用户留存与第三方工具解析。
 */
public record PersonalDataExport(
        int schemaVersion,
        String exportedAt,
        Integer userId,
        Profile profile,
        List<RecordItem> records,
        List<CharStatItem> charStats) {

    public static final int SCHEMA_VERSION = 1;

    /** 公开档案快照；下游不可用时 profile 允许为 null。 */
    public record Profile(String username, String nickname, String signature) {
    }

    public record RecordItem(
            Integer recordId,
            String gameMode,
            Integer totalChars,
            Integer correctChars,
            Integer errorCount,
            BigDecimal avgSpeed,
            BigDecimal peakSpeed,
            BigDecimal avgAccuracy,
            BigDecimal peakAccuracy,
            Integer totalScore,
            Integer roundNum,
            Integer gameDuration,
            String playedAt) {
    }

    public record CharStatItem(
            String charValue,
            String charType,
            Integer totalAttempts,
            Integer correctAttempts,
            Integer errorCount,
            BigDecimal averageAccuracy,
            BigDecimal recentAccuracy) {
    }
}
