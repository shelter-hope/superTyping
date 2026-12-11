package com.typinggame.game.domain.stats.service.impl;

import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.stats.RoundComparisonDTO;
import com.typinggame.game.domain.record.entity.GameRecord;
import com.typinggame.game.domain.record.service.GameRecordQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RoundComparisonServiceImplTest {

    private GameRecordQueryService gameRecordQueryService;
    private RoundComparisonServiceImpl service;

    @BeforeEach
    void setUp() {
        gameRecordQueryService = mock(GameRecordQueryService.class);
        service = new RoundComparisonServiceImpl(gameRecordQueryService);
    }

    private static GameRecord record(int id, int userId, String mode, Integer score, String speed, String accuracy) {
        GameRecord record = new GameRecord();
        record.setRecordId(id);
        record.setUserId(userId);
        record.setGameMode(mode);
        record.setTotalScore(score);
        record.setAvgSpeed(speed == null ? null : new BigDecimal(speed));
        record.setAvgAccuracy(accuracy == null ? null : new BigDecimal(accuracy));
        return record;
    }

    @Test
    void rejectsMissingRecordAndForeignRecord() {
        when(gameRecordQueryService.getRecord(404))
                .thenThrow(BusinessException.notFound("对局记录不存在"));
        assertEquals(404, assertThrows(BusinessException.class, () -> service.getComparison(7, 404)).getCode());

        when(gameRecordQueryService.getRecord(9)).thenReturn(record(9, 8, "endless", 90, "120", "96"));
        assertEquals(403, assertThrows(BusinessException.class, () -> service.getComparison(7, 9)).getCode());
    }

    @Test
    void comparesCurrentRoundWithPersonalHistoryAndSameLevelPeers() {
        GameRecord current = record(100, 7, "endless", 90, "120.5", "96.0");
        when(gameRecordQueryService.getRecord(100)).thenReturn(current);
        when(gameRecordQueryService.findModeHistoryExcluding(eq(7), eq("endless"), eq(100), eq(500)))
                .thenReturn(List.of(
                        record(98, 7, "endless", 80, "100.0", "94.0"),
                        record(97, 7, "endless", 70, "110.0", "90.0")));
        when(gameRecordQueryService.aggregatePeerStats(eq("endless"), eq(7), any(Date.class),
                eq(new BigDecimal("91.0")), eq(new BigDecimal("100"))))
                .thenReturn(new GameRecordQueryService.PeerStats(30L, new BigDecimal("85.5"),
                        new BigDecimal("115.2"), new BigDecimal("95.4")));

        RoundComparisonDTO result = service.getComparison(7, 100);

        assertEquals(2, result.getHistoryGames());
        assertEquals(new BigDecimal("75.0"), result.getHistoryAvgScore());
        assertEquals(new BigDecimal("105.0"), result.getHistoryAvgSpeed());
        assertEquals(new BigDecimal("92.0"), result.getHistoryAvgAccuracy());
        assertEquals(80, result.getHistoryBestScore());
        assertEquals(new BigDecimal("110.0"), result.getHistoryBestSpeed());
        assertEquals(new BigDecimal("94.0"), result.getHistoryBestAccuracy());
        assertEquals(30L, result.getPeerGames());
        assertEquals(new BigDecimal("85.5"), result.getPeerAvgScore());
        assertEquals(new BigDecimal("115.2"), result.getPeerAvgSpeed());
        assertEquals(new BigDecimal("95.4"), result.getPeerAvgAccuracy());
        assertEquals(new BigDecimal("5"), result.getPeerAccuracyBand());
        assertNotNull(result.getCurrentAvgAccuracy());
    }

    @Test
    void skipsPeerAggregationWhenCurrentAccuracyIsMissing() {
        GameRecord current = record(101, 7, "dictionary", 60, "90.0", null);
        when(gameRecordQueryService.getRecord(101)).thenReturn(current);
        when(gameRecordQueryService.findModeHistoryExcluding(eq(7), eq("dictionary"), eq(101), eq(500)))
                .thenReturn(List.of());

        RoundComparisonDTO result = service.getComparison(7, 101);

        assertEquals(0, result.getHistoryGames());
        assertNull(result.getHistoryAvgScore());
        assertNull(result.getHistoryBestScore());
        assertNull(result.getPeerGames());
        verify(gameRecordQueryService, never()).aggregatePeerStats(any(), any(), any(), any(), any());
    }
}
