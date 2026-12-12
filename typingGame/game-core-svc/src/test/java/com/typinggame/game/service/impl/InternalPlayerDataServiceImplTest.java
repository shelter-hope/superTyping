package com.typinggame.game.service.impl;

import com.typinggame.dto.game.GameRecordSummaryDTO;
import com.typinggame.dto.stats.WeakCharDTO;
import com.typinggame.game.domain.record.entity.GameRecord;
import com.typinggame.game.domain.record.repository.GameRecordRepository;
import com.typinggame.game.domain.stats.entity.CharacterStats;
import com.typinggame.game.domain.stats.repository.CharacterStatsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 跨服务只读玩家数据契约：匿名降级空列表、limit 收敛（默认 20 / 上限 100）与摘要字段映射。
 */
class InternalPlayerDataServiceImplTest {

    private final GameRecordRepository gameRecordRepository = mock(GameRecordRepository.class);
    private final CharacterStatsRepository characterStatsRepository = mock(CharacterStatsRepository.class);
    private InternalPlayerDataServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new InternalPlayerDataServiceImpl(gameRecordRepository, characterStatsRepository);
    }

    @Test
    void recentRecordsReturnsEmptyForAnonymousUser() {
        assertTrue(service.recentRecords(null, 10).isEmpty());
        verifyNoInteractions(gameRecordRepository);
    }

    @Test
    void recentRecordsMapsFieldsAndDefaultsLimit() {
        GameRecord record = new GameRecord();
        record.setRecordId(5);
        record.setUserId(7);
        record.setGameMode("endless");
        record.setTotalChars(100);
        record.setCorrectChars(95);
        record.setAvgAccuracy(BigDecimal.valueOf(95));
        record.setAvgSpeed(BigDecimal.valueOf(120));
        record.setTotalScore(300);
        record.setCreateTime(new Date(0));
        when(gameRecordRepository.findByUserId(7, PageRequest.of(0, 20))).thenReturn(List.of(record));

        List<GameRecordSummaryDTO> result = service.recentRecords(7, 0);

        assertEquals(1, result.size());
        assertEquals(5, result.get(0).getRecordId());
        assertEquals("endless", result.get(0).getGameMode());
        assertEquals(95, result.get(0).getCorrectChars());
        assertEquals(300, result.get(0).getTotalScore());
    }

    @Test
    void recentRecordsCapsLimitAtHundred() {
        when(gameRecordRepository.findByUserId(7, PageRequest.of(0, 100))).thenReturn(List.of());

        assertTrue(service.recentRecords(7, 500).isEmpty());
        verify(gameRecordRepository).findByUserId(7, PageRequest.of(0, 100));
    }

    @Test
    void recordsBetweenRequiresUserAndWindow() {
        assertTrue(service.recordsBetween(null, new Date(), new Date()).isEmpty());
        assertTrue(service.recordsBetween(7, null, new Date()).isEmpty());
        assertTrue(service.recordsBetween(7, new Date(), null).isEmpty());
        verifyNoInteractions(gameRecordRepository);
    }

    @Test
    void recordsBetweenMapsRows() {
        Date start = new Date(0);
        Date end = new Date(1000);
        GameRecord record = new GameRecord();
        record.setRecordId(3);
        record.setUserId(7);
        when(gameRecordRepository.findByUserIdAndCreateTimeBetween(7, start, end)).thenReturn(List.of(record));

        assertEquals(3, service.recordsBetween(7, start, end).get(0).getRecordId());
    }

    @Test
    void weakCharsSkipsAnonymousAndClampsLimit() {
        assertTrue(service.weakChars(null, 5).isEmpty());

        CharacterStats stats = new CharacterStats();
        stats.setUserId(7);
        stats.setCharValue("q");
        stats.setCharType("lower");
        stats.setTotalAttempts(10);
        stats.setCorrectAttempts(8);
        stats.setErrorCount(2);
        stats.setAverageAccuracy(BigDecimal.valueOf(80));
        stats.setRecentAccuracy(BigDecimal.valueOf(70));
        when(characterStatsRepository.findByUserIdOrderByAverageAccuracyAsc(7, PageRequest.of(0, 20)))
                .thenReturn(List.of(stats));

        List<WeakCharDTO> result = service.weakChars(7, -1);

        assertEquals("q", result.get(0).getCharValue());
        assertEquals(2, result.get(0).getErrorCount());
        assertEquals(BigDecimal.valueOf(70), result.get(0).getRecentAccuracy());
        verifyNoInteractions(gameRecordRepository);
    }
}
