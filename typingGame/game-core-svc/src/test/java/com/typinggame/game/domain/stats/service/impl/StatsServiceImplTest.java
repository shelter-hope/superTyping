package com.typinggame.game.domain.stats.service.impl;

import com.typinggame.game.domain.record.entity.GameRecord;
import com.typinggame.game.domain.record.service.GameRecordQueryService;
import com.typinggame.game.domain.stats.entity.CharacterStats;
import com.typinggame.game.domain.stats.repository.CharacterStatsRepository;
import com.typinggame.dto.stats.ErrorComparisonDTO;
import com.typinggame.dto.stats.RoundTrendPointDTO;
import com.typinggame.dto.stats.TrainingPackDTO;
import com.typinggame.dto.stats.TrainingSuggestionDTO;
import com.typinggame.dto.stats.TrendPointDTO;
import com.typinggame.dto.stats.TypingBehaviorDTO;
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

    @Test
    void typingBehaviorAggregatesRecordsAndCharacterErrors() {
        when(gameRecordQueryService.findRecentByUser(7, 500)).thenReturn(List.of(
                record(1, "2026-12-09T06:00:00Z", "endless", bd("200"), bd("240"), bd("95"), bd("98"), 100, 95),
                record(2, "2026-12-10T06:00:00Z", "endless", bd("220"), bd("260"), bd("97"), bd("99"), 200, 190)));
        CharacterStats typed = character("q", 3, "80.0");
        CharacterStats untyped = character("1", 2, null);
        untyped.setCharType(null);
        CharacterStats clean = character("x", 0, "99.0");
        when(characterStatsRepository.findByUserId(7)).thenReturn(List.of(typed, untyped, clean));
        when(characterStatsRepository.findByUserIdOrderByErrorCountDesc(eq(7), any(PageRequest.class)))
                .thenReturn(List.of(typed, untyped));

        TypingBehaviorDTO result = service.analyzeTypingBehavior(7);

        assertThat(result.getTotalGames()).isEqualTo(2);
        assertThat(result.getAvgSpeed()).isEqualTo(210.0);
        assertThat(result.getSpeedStdDev()).isEqualTo(10.0);
        assertThat(result.getAvgAccuracy()).isEqualTo(96.0);
        assertThat(result.getTotalChars()).isEqualTo(300);
        assertThat(result.getTotalErrors()).isEqualTo(15);
        assertThat(result.getRecentSpeeds()).containsExactly(200.0, 220.0);
        // 无字符类型的错误归入 other，零错误字符不进入分布
        assertThat(result.getErrorDistributionByType()).containsEntry("lower", 3).containsEntry("other", 2)
                .hasSize(2);
        assertThat(result.getTopErrorChars()).hasSize(2);
        assertThat(result.getTopErrorChars().get(1).getAccuracy()).isNull();
    }

    @Test
    void typingBehaviorHandlesEmptyData() {
        when(gameRecordQueryService.findRecentByUser(7, 500)).thenReturn(List.of());
        when(characterStatsRepository.findByUserId(7)).thenReturn(List.of());
        when(characterStatsRepository.findByUserIdOrderByErrorCountDesc(eq(7), any(PageRequest.class)))
                .thenReturn(List.of());

        TypingBehaviorDTO result = service.analyzeTypingBehavior(7);

        assertThat(result.getTotalGames()).isZero();
        assertThat(result.getAvgSpeed()).isZero();
        assertThat(result.getSpeedStdDev()).isZero();
        assertThat(result.getTotalChars()).isZero();
        assertThat(result.getTotalErrors()).isZero();
        assertThat(result.getRecentSpeeds()).isEmpty();
    }

    @Test
    void trainingSuggestionsListWeakCharsAndComputeRecentAverages() {
        when(characterStatsRepository.findByUserIdOrderByAverageAccuracyAsc(eq(7), any(PageRequest.class)))
                .thenReturn(List.of(character("q", 8, "86.0"), character("z", 6, "88.0")));
        when(gameRecordQueryService.findRecentByUser(7, 20)).thenReturn(List.of(
                record(1, "2026-12-09T06:00:00Z", "endless", bd("150"), bd("180"), bd("88"), bd("92"), 100, 88),
                record(2, "2026-12-10T06:00:00Z", "endless", bd("170"), bd("190"), bd("90"), bd("93"), 100, 90)));

        TrainingSuggestionDTO result = service.getTrainingSuggestions(7);

        assertThat(result.getFocusChars()).hasSize(2);
        assertThat(result.getSuggestedMode()).isEqualTo("endless");
        assertThat(result.getSummary()).contains("q、z");
        assertThat(result.getRecentAccuracy()).isEqualTo(89.0);
        assertThat(result.getRecentSpeed()).isEqualTo(160.0);
    }

    @Test
    void trainingSuggestionsFallBackWhenNoWeakChars() {
        when(characterStatsRepository.findByUserIdOrderByAverageAccuracyAsc(eq(7), any(PageRequest.class)))
                .thenReturn(List.of());
        when(gameRecordQueryService.findRecentByUser(7, 20)).thenReturn(List.of());

        TrainingSuggestionDTO result = service.getTrainingSuggestions(7);

        assertThat(result.getFocusChars()).isEmpty();
        assertThat(result.getSummary()).isEqualTo("暂无易错字符数据，多玩几局后会给出针对性建议。");
        assertThat(result.getRecentAccuracy()).isZero();
        assertThat(result.getRecentSpeed()).isZero();
    }

    @Test
    void progressTrendGroupsByDayAndSkipsRecordsWithoutCreateTime() {
        GameRecord first = record(1, "2026-12-09T06:00:00Z", "endless", bd("200"), bd("240"), bd("96"), bd("98"), 100, 95);
        GameRecord second = record(2, "2026-12-09T07:00:00Z", "endless", bd("220"), bd("260"), bd("98"), bd("99"), 200, 190);
        GameRecord missingTime = record(3, "2026-12-09T08:00:00Z", "endless", bd("999"), bd("999"), bd("1"), bd("1"), 1, 0);
        missingTime.setCreateTime(null);
        when(gameRecordQueryService.findByUserAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class)))
                .thenReturn(List.of(first, second, missingTime));

        List<TrendPointDTO> points = service.getProgressTrend(7, "week");

        assertThat(points).hasSize(1);
        TrendPointDTO point = points.get(0);
        assertThat(point.getGameCount()).isEqualTo(2);
        assertThat(point.getAvgSpeed()).isEqualTo(210.0);
        assertThat(point.getPeakSpeed()).isEqualTo(260.0);
        assertThat(point.getAvgAccuracy()).isEqualTo(97.0);
        assertThat(point.getPeakAccuracy()).isEqualTo(99.0);
        assertThat(point.getErrorCount()).isEqualTo(15);
    }

    @Test
    void trendGroupsByMonthAndYearLabels() {
        GameRecord first = record(1, "2026-12-09T06:00:00Z", "endless", bd("200"), bd("240"), bd("96"), bd("98"), 100, 95);
        GameRecord second = record(2, "2026-12-09T07:00:00Z", "endless", bd("220"), bd("260"), bd("98"), bd("99"), 200, 190);
        when(gameRecordQueryService.findByUserAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class)))
                .thenReturn(List.of(first, second));

        String expectedMonday = java.time.LocalDate.of(2026, 12, 9)
                .with(java.time.DayOfWeek.MONDAY).toString();
        assertThat(service.getTrendData(7, "month")).extracting(TrendPointDTO::getLabel)
                .containsExactly(expectedMonday);
        assertThat(service.getTrendData(7, "year")).extracting(TrendPointDTO::getLabel)
                .containsExactly("2026-12");
    }

    @Test
    void trendReturnsEmptyWhenNoRecords() {
        when(gameRecordQueryService.findByUserAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class)))
                .thenReturn(List.of());

        assertThat(service.getTrendData(7, "week")).isEmpty();
    }

    @Test
    void trendRangeAliasesNormalizeAndDelegate() {
        when(gameRecordQueryService.findByUserAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class)))
                .thenReturn(List.of());

        assertThat(service.getTrendData(7, "three-days")).isEmpty();
        assertThat(service.getSpeedTrend(7, "all")).isEmpty();
        assertThat(service.getAccuracyTrend(7, null)).isEmpty();
        assertThat(service.getProgressTrend(7, "bogus")).isEmpty();
        assertThat(service.getTrendData(7, "month")).isEmpty();
        assertThat(service.getTrendData(7, "3days")).isEmpty();
    }

    @Test
    void errorComparisonComputesNegativeRateAndMapsTopErrors() {
        GameRecord thisWeek = record(1, "2026-12-09T06:00:00Z", "endless", bd("200"), bd("240"), bd("96"), bd("98"), 100, 90);
        GameRecord lastWeek = record(2, "2026-12-02T06:00:00Z", "endless", bd("180"), bd("210"), bd("94"), bd("97"), 100, 80);
        when(gameRecordQueryService.findByUserAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class)))
                .thenReturn(List.of(thisWeek), List.of(lastWeek));
        when(characterStatsRepository.findByUserIdOrderByErrorCountDesc(eq(7), any(PageRequest.class)))
                .thenReturn(List.of(character("q", 5, "88.0")));

        ErrorComparisonDTO result = service.getErrorComparison(7);

        assertThat(result.getThisWeekErrors()).isEqualTo(10);
        assertThat(result.getLastWeekErrors()).isEqualTo(20);
        assertThat(result.getChange()).isEqualTo(-10);
        assertThat(result.getChangeRate()).isEqualTo(-0.5);
        assertThat(result.getThisWeekTopErrors()).hasSize(1);
        assertThat(result.getLastWeekTopErrors()).isEqualTo(result.getThisWeekTopErrors());
    }

    @Test
    void errorComparisonRateIsOneWhenLastWeekEmptyButThisWeekHasErrors() {
        GameRecord thisWeek = record(1, "2026-12-09T06:00:00Z", "endless", bd("200"), bd("240"), bd("96"), bd("98"), 100, 95);
        when(gameRecordQueryService.findByUserAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class)))
                .thenReturn(List.of(thisWeek), List.of());
        when(characterStatsRepository.findByUserIdOrderByErrorCountDesc(eq(7), any(PageRequest.class)))
                .thenReturn(List.of());

        ErrorComparisonDTO result = service.getErrorComparison(7);

        assertThat(result.getThisWeekErrors()).isEqualTo(5);
        assertThat(result.getLastWeekErrors()).isZero();
        assertThat(result.getChange()).isEqualTo(5);
        assertThat(result.getChangeRate()).isEqualTo(1.0);
    }

    @Test
    void errorComparisonRateIsZeroWhenBothWeeksEmpty() {
        when(gameRecordQueryService.findByUserAndCreateTimeBetween(eq(7), any(Date.class), any(Date.class)))
                .thenReturn(List.of(), List.of());
        when(characterStatsRepository.findByUserIdOrderByErrorCountDesc(eq(7), any(PageRequest.class)))
                .thenReturn(List.of());

        ErrorComparisonDTO result = service.getErrorComparison(7);

        assertThat(result.getThisWeekErrors()).isZero();
        assertThat(result.getChangeRate()).isZero();
        assertThat(result.getThisWeekTopErrors()).isEmpty();
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

    private CharacterStats character(String value, int errors, String accuracy) {
        CharacterStats stats = new CharacterStats();
        stats.setCharValue(value);
        stats.setErrorCount(errors);
        stats.setAverageAccuracy(accuracy == null ? null : new BigDecimal(accuracy));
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
