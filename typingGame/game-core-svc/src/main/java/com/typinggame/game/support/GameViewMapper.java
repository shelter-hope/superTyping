package com.typinggame.game.support;

import com.typinggame.game.domain.stats.dto.CharacterStatsView;
import com.typinggame.game.domain.record.dto.GameRecordView;
import com.typinggame.game.domain.stats.entity.CharacterStats;
import com.typinggame.game.domain.record.entity.GameRecord;

/** game-core 实体 → 公开 API 视图。 */
public final class GameViewMapper {
    private GameViewMapper() {
    }

    public static GameRecordView toRecordView(GameRecord record) {
        if (record == null) {
            return null;
        }
        return new GameRecordView(
                record.getRecordId(),
                record.getUserId(),
                record.getGameMode(),
                record.getSelectedChars(),
                record.getRoundNum(),
                record.getTotalScore(),
                record.getTotalChars(),
                record.getCorrectChars(),
                record.getAvgSpeed(),
                record.getPeakSpeed(),
                record.getAvgAccuracy(),
                record.getPeakAccuracy(),
                record.getGameDuration(),
                record.getSessionId(),
                record.getLastRoundId(),
                record.getAccuracyRatio(),
                record.getGameDurationMs(),
                record.getDataVersion(),
                record.getCreateTime()
        );
    }

    public static CharacterStatsView toStatsView(CharacterStats stats) {
        if (stats == null) {
            return null;
        }
        return new CharacterStatsView(
                stats.getStatId(),
                stats.getUserId(),
                stats.getCharValue(),
                stats.getCharType(),
                stats.getTotalAttempts(),
                stats.getCorrectAttempts(),
                stats.getErrorCount(),
                stats.getAverageAccuracy(),
                stats.getRecentAccuracy(),
                stats.getUpdateTime()
        );
    }
}
