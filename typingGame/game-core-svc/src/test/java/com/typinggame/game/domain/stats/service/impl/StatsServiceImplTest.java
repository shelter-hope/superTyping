package com.typinggame.game.domain.stats.service.impl;

import com.typinggame.game.domain.record.entity.GameRecord;
import com.typinggame.game.domain.record.repository.GameRecordRepository;
import com.typinggame.game.domain.stats.repository.CharacterStatsRepository;
import com.typinggame.dto.stats.RoundTrendPointDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 逐局趋势序列的映射与边界：空数据、DTO 字段、错字口径、时间升序、limit 上限收敛。
 * 仓储查询走单次分页，不把整段时间的对局全量读入内存。
 */
@ExtendWith(MockitoExtension.class)
class StatsServiceImplTest {

    @Mock
    private GameRecordRepository gameRecordRepository;

    @Mock
    private CharacterStatsRepository characterStatsRepository;

    private StatsServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new StatsServiceImpl(gameRecordRepository, characterStatsRepository);
    }

    @Test
    void roundTrendReturnsEmptyWhenNoRecords() {
        when(gameRecordRepository.findByUserIdAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class),
                any(Pageable.class))).thenReturn(List.of());

        assertThat(service.getRoundTrend(7, "week", 50)).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void roundTrendMapsFieldsAndOrdersAscending() {
        GameRecord later = record(2, "2026-12-10T10:00:00Z", "endless", new BigDecimal("212.4"),
                new BigDecimal("260.0"), new BigDecimal("97.5"), new BigDecimal("99.0"), 100, 95);
        GameRecord earlier = record(1, "2026-12-09T09:00:00Z", "classic", new BigDecimal("180.0"),
                new BigDecimal("210.0"), new BigDecimal("95.0"), new BigDecimal("98.0"), 90, 88);
        when(gameRecordRepository.findByUserIdAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class),
                any(Pageable.class))).thenReturn(List.of(later, earlier));

        List<RoundTrendPointDTO> points = service.getRoundTrend(7, "week", 50);

        assertThat(points).extracting(RoundTrendPointDTO::getRecordId).containsExactly(1, 2);
        assertThat(points.get(1).getGameMode()).isEqualTo("endless");
        assertThat(points.get(1).getAvgSpeed()).isEqualTo(212.4);
        assertThat(points.get(1).getPeakSpeed()).isEqualTo(260.0);
        assertThat(points.get(1).getAvgAccuracy()).isEqualTo(97.5);
        assertThat(points.get(1).getPeakAccuracy()).isEqualTo(99.0);
        // 错字口径与聚合趋势一致：总字符 - 正确字符
        assertThat(points.get(1).getErrorCount()).isEqualTo(5);
        assertThat(points.get(1).getPlayedAt()).isEqualTo("2026-12-10T10:00:00Z");
    }

    @Test
    @SuppressWarnings("unchecked")
    void roundTrendCapsLimitToUpperBound() {
        when(gameRecordRepository.findByUserIdAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class),
                any(Pageable.class))).thenReturn(List.of());

        service.getRoundTrend(7, "year", 10_000);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(gameRecordRepository).findByUserIdAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class),
                pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(200);
    }

    @Test
    void roundTrendClampsNonPositiveLimitToOne() {
        when(gameRecordRepository.findByUserIdAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class),
                any(Pageable.class))).thenReturn(List.of());

        service.getRoundTrend(7, "week", 0);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(gameRecordRepository).findByUserIdAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class),
                pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(1);
    }

    private GameRecord record(int id, String createTimeIso, String gameMode, BigDecimal avgSpeed,
                              BigDecimal peakSpeed, BigDecimal avgAccuracy, BigDecimal peakAccuracy,
                              int totalChars, int correctChars) {
        GameRecord record = new GameRecord();
        record.setRecordId(id);
        record.setCreateTime(Date.from(java.time.Instant.parse(createTimeIso)));
        record.setGameMode(gameMode);
        record.setAvgSpeed(avgSpeed);
        record.setPeakSpeed(peakSpeed);
        record.setAvgAccuracy(avgAccuracy);
        record.setPeakAccuracy(peakAccuracy);
        record.setTotalChars(totalChars);
        record.setCorrectChars(correctChars);
        return record;
    }
}
