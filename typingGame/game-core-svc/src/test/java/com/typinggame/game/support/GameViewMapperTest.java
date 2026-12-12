package com.typinggame.game.support;

import com.typinggame.game.domain.record.dto.GameRecordView;
import com.typinggame.game.domain.record.entity.GameRecord;
import com.typinggame.game.domain.stats.dto.CharacterStatsView;
import com.typinggame.game.domain.stats.entity.CharacterStats;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * 出站视图映射护栏：字段逐一透传、源对象为空时不构造视图。
 */
class GameViewMapperTest {

    @Test
    void nullSourcesMapToNull() {
        assertNull(GameViewMapper.toRecordView(null));
        assertNull(GameViewMapper.toStatsView(null));
    }

    @Test
    void gameRecordFieldsArePassedThrough() {
        Date createTime = new Date(1_700_000_000_000L);
        GameRecord record = new GameRecord();
        record.setRecordId(11);
        record.setUserId(7);
        record.setGameMode("endless");
        record.setSelectedChars("lower,number");
        record.setRoundNum(3);
        record.setTotalScore(900);
        record.setTotalChars(400);
        record.setCorrectChars(380);
        record.setAvgSpeed(new BigDecimal("210.5"));
        record.setPeakSpeed(new BigDecimal("260.0"));
        record.setAvgAccuracy(new BigDecimal("96.2"));
        record.setPeakAccuracy(new BigDecimal("98.0"));
        record.setGameDuration(60_000);
        record.setSessionId(88L);
        record.setLastRoundId(99L);
        record.setAccuracyRatio(new BigDecimal("0.95"));
        record.setGameDurationMs(61_000L);
        record.setDataVersion(2);
        record.setCreateTime(createTime);

        GameRecordView view = GameViewMapper.toRecordView(record);

        assertEquals(11, view.recordId());
        assertEquals(7, view.userId());
        assertEquals("endless", view.gameMode());
        assertEquals("lower,number", view.selectedChars());
        assertEquals(3, view.roundNum());
        assertEquals(900, view.totalScore());
        assertEquals(400, view.totalChars());
        assertEquals(380, view.correctChars());
        assertEquals(new BigDecimal("210.5"), view.avgSpeed());
        assertEquals(new BigDecimal("260.0"), view.peakSpeed());
        assertEquals(new BigDecimal("96.2"), view.avgAccuracy());
        assertEquals(new BigDecimal("98.0"), view.peakAccuracy());
        assertEquals(60_000, view.gameDuration());
        assertEquals(88L, view.sessionId());
        assertEquals(99L, view.lastRoundId());
        assertEquals(new BigDecimal("0.95"), view.accuracyRatio());
        assertEquals(61_000L, view.gameDurationMs());
        assertEquals(2, view.dataVersion());
        assertSame(createTime, view.createTime());
    }

    @Test
    void characterStatsFieldsArePassedThrough() {
        Date updateTime = new Date(1_700_000_500_000L);
        CharacterStats stats = new CharacterStats();
        stats.setStatId(5);
        stats.setUserId(7);
        stats.setCharValue("a");
        stats.setCharType("lower");
        stats.setTotalAttempts(120);
        stats.setCorrectAttempts(110);
        stats.setErrorCount(10);
        stats.setAverageAccuracy(new BigDecimal("91.7"));
        stats.setRecentAccuracy(new BigDecimal("94.0"));
        stats.setUpdateTime(updateTime);

        CharacterStatsView view = GameViewMapper.toStatsView(stats);

        assertEquals(5, view.statId());
        assertEquals(7, view.userId());
        assertEquals("a", view.charValue());
        assertEquals("lower", view.charType());
        assertEquals(120, view.totalAttempts());
        assertEquals(110, view.correctAttempts());
        assertEquals(10, view.errorCount());
        assertEquals(new BigDecimal("91.7"), view.averageAccuracy());
        assertEquals(new BigDecimal("94.0"), view.recentAccuracy());
        assertSame(updateTime, view.updateTime());
    }
}
