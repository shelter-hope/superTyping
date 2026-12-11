package com.typinggame.game.domain.stats.service.impl;

import com.typinggame.game.domain.record.entity.GameRecord;
import com.typinggame.game.domain.record.service.GameRecordQueryService;
import com.typinggame.game.domain.stats.entity.CharacterStats;
import com.typinggame.game.domain.stats.repository.CharacterStatsRepository;
import com.typinggame.dto.stats.RoundTrendPointDTO;
import com.typinggame.dto.stats.TrainingPackDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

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
    private GameRecordQueryService gameRecordQueryService;

    @Mock
    private CharacterStatsRepository characterStatsRepository;

    private StatsServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new StatsServiceImpl(gameRecordQueryService, characterStatsRepository);
    }

    @Test
    void roundTrendReturnsEmptyWhenNoRecords() {
        when(gameRecordQueryService.findRecentByUserAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class),
                eq(50))).thenReturn(List.of());

        assertThat(service.getRoundTrend(7, "week", 50)).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void roundTrendMapsFieldsAndOrdersAscending() {
        GameRecord later = record(2, "2026-12-10T10:00:00Z", "endless", new BigDecimal("212.4"),
                new BigDecimal("260.0"), new BigDecimal("97.5"), new BigDecimal("99.0"), 100, 95);
        GameRecord earlier = record(1, "2026-12-09T09:00:00Z", "classic", new BigDecimal("180.0"),
                new BigDecimal("210.0"), new BigDecimal("95.0"), new BigDecimal("98.0"), 90, 88);
        when(gameRecordQueryService.findRecentByUserAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class),
                eq(50))).thenReturn(List.of(later, earlier));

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
    void roundTrendCapsLimitToUpperBound() {
        when(gameRecordQueryService.findRecentByUserAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class),
                eq(200))).thenReturn(List.of());

        service.getRoundTrend(7, "year", 10_000);

        verify(gameRecordQueryService).findRecentByUserAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class),
                eq(200));
    }

    @Test
    void roundTrendClampsNonPositiveLimitToOne() {
        when(gameRecordQueryService.findRecentByUserAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class),
                eq(1))).thenReturn(List.of());

        service.getRoundTrend(7, "week", 0);

        verify(gameRecordQueryService).findRecentByUserAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class),
                eq(1));
    }

    @Test
    void periodComparisonAggregatesBothWindowsAndComputesDeltas() {
        GameRecord current1 = record(1, "2026-12-09T09:00:00Z", "endless", new BigDecimal("200.0"),
                new BigDecimal("240.0"), new BigDecimal("96.0"), new BigDecimal("98.0"), 100, 95);
        current1.setTotalScore(900);
        GameRecord current2 = record(2, "2026-12-10T09:00:00Z", "endless", new BigDecimal("220.0"),
                new BigDecimal("260.0"), new BigDecimal("98.0"), new BigDecimal("99.0"), 200, 190);
        current2.setTotalScore(950);
        GameRecord previous1 = record(3, "2026-12-01T09:00:00Z", "endless", new BigDecimal("180.0"),
                new BigDecimal("210.0"), new BigDecimal("94.0"), new BigDecimal("97.0"), 100, 80);
        previous1.setTotalScore(800);
        when(gameRecordQueryService.findByUserAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class)))
                .thenReturn(List.of(current1, current2), List.of(previous1));

        var result = service.getPeriodComparison(7, "week");

        assertThat(result.getPeriod()).isEqualTo("week");
        assertThat(result.getCurrentGames()).isEqualTo(2);
        assertThat(result.getPreviousGames()).isEqualTo(1);
        assertThat(result.getCurrentAvgSpeed()).isEqualTo(210.0);
        assertThat(result.getPreviousAvgSpeed()).isEqualTo(180.0);
        assertThat(result.getCurrentAvgAccuracy()).isEqualTo(97.0);
        assertThat(result.getPreviousAvgAccuracy()).isEqualTo(94.0);
        assertThat(result.getCurrentErrors()).isEqualTo(15);
        assertThat(result.getPreviousErrors()).isEqualTo(20);
        assertThat(result.getCurrentBestScore()).isEqualTo(950);
        assertThat(result.getPreviousBestScore()).isEqualTo(800);
        assertThat(result.getSpeedDelta()).isEqualTo(30.0);
        assertThat(result.getAccuracyDelta()).isEqualTo(3.0);
        assertThat(result.getErrorsDelta()).isEqualTo(-5);
        assertThat(result.getGamesDelta()).isEqualTo(1);
        assertThat(result.getBestScoreDelta()).isEqualTo(150);
    }

    @Test
    void periodComparisonTreatsEmptyWindowsAsZeroAndNormalizesMonth() {
        when(gameRecordQueryService.findByUserAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class)))
                .thenReturn(List.of(), List.of());

        var result = service.getPeriodComparison(7, "month");

        assertThat(result.getPeriod()).isEqualTo("month");
        assertThat(result.getCurrentLabel()).contains("30");
        assertThat(result.getCurrentGames()).isZero();
        assertThat(result.getPreviousGames()).isZero();
        assertThat(result.getSpeedDelta()).isEqualTo(0.0);
        assertThat(result.getAccuracyDelta()).isEqualTo(0.0);
        assertThat(result.getErrorsDelta()).isZero();
        assertThat(result.getBestScoreDelta()).isZero();
    }

    @Test
    void trainingPackBuildsAccuracyPlanFromRecentStatsAndFocusChars() {
        when(characterStatsRepository.findByUserIdOrderByAverageAccuracyAsc(eq(7), any(PageRequest.class)))
                .thenReturn(List.of(character("q", 8, "86.0"), character("z", 6, "88.0")));
        when(gameRecordQueryService.findRecentByUser(7, 20)).thenReturn(List.of(
                record(1, "2026-12-09T09:00:00Z", "endless", new BigDecimal("150.0"),
                        new BigDecimal("180.0"), new BigDecimal("88.0"), new BigDecimal("92.0"), 100, 88),
                record(2, "2026-12-10T09:00:00Z", "endless", new BigDecimal("160.0"),
                        new BigDecimal("190.0"), new BigDecimal("90.0"), new BigDecimal("93.0"), 100, 90)));

        TrainingPackDTO pack = service.getTrainingPack(7);

        assertThat(pack.getGoalType()).isEqualTo("ACCURACY");
        assertThat(pack.getTitle()).isEqualTo("准确率专项包");
        assertThat(pack.getTargetGames()).isEqualTo(11);
        assertThat(pack.getSessions()).hasSize(3);
        assertThat(pack.getFocusChars()).containsExactly("q", "z");
        assertThat(pack.getSessions().get(1).getFocusChars()).containsExactly("q", "z");
        assertThat(pack.getSessions().get(2).getTargetAccuracy()).isEqualTo(91.0);
        assertThat(pack.getSummary()).contains("重点字符").contains("q、z");
    }

    @Test
    void trainingPackFallsBackToBaselineWithoutRecentRecords() {
        when(characterStatsRepository.findByUserIdOrderByAverageAccuracyAsc(eq(7), any(PageRequest.class)))
                .thenReturn(List.of());
        when(gameRecordQueryService.findRecentByUser(7, 20)).thenReturn(List.of());

        TrainingPackDTO pack = service.getTrainingPack(7);

        assertThat(pack.getGoalType()).isEqualTo("BASELINE");
        assertThat(pack.getTargetGames()).isEqualTo(11);
        assertThat(pack.getSessions()).extracting(TrainingPackDTO.Session::getTargetAccuracy)
                .containsExactly(90.0, 92.0, 95.0);
    }

    @Test
    void trainingPackSwitchesToSpeedPlanWhenAccuracyHealthyButSpeedLow() {
        when(characterStatsRepository.findByUserIdOrderByAverageAccuracyAsc(eq(7), any(PageRequest.class)))
                .thenReturn(List.of());
        when(gameRecordQueryService.findRecentByUser(7, 20)).thenReturn(List.of(
                record(1, "2026-12-10T09:00:00Z", "endless", new BigDecimal("150.0"),
                        new BigDecimal("180.0"), new BigDecimal("96.0"), new BigDecimal("99.0"), 100, 96)));

        TrainingPackDTO pack = service.getTrainingPack(7);

        assertThat(pack.getGoalType()).isEqualTo("SPEED");
        assertThat(pack.getTitle()).isEqualTo("速度专项包");
        assertThat(pack.getSessions().get(2).getTargetAccuracy()).isEqualTo(98.0);
    }

    private CharacterStats character(String value, int errors, String accuracy) {
        CharacterStats stats = new CharacterStats();
        stats.setCharValue(value);
        stats.setErrorCount(errors);
        stats.setAverageAccuracy(new BigDecimal(accuracy));
        stats.setCharType("lower");
        return stats;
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
