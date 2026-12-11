package com.typinggame.game.domain.stats.service.impl;

import com.typinggame.dto.stats.ErrorComparisonDTO;
import com.typinggame.dto.stats.PeriodComparisonDTO;
import com.typinggame.dto.stats.RoundTrendPointDTO;
import com.typinggame.dto.stats.TrainingPackDTO;
import com.typinggame.dto.stats.TrainingSuggestionDTO;
import com.typinggame.dto.stats.TrendPointDTO;
import com.typinggame.dto.stats.TypingBehaviorDTO;
import com.typinggame.game.domain.record.entity.GameRecord;
import com.typinggame.game.domain.stats.entity.CharacterStats;
import com.typinggame.game.domain.stats.repository.CharacterStatsRepository;
import com.typinggame.game.domain.record.service.GameRecordQueryService;
import com.typinggame.game.domain.stats.service.StatsService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 领域服务实现：承接 Controller/用例编排。
 */
@Service
public class StatsServiceImpl implements StatsService {

    private static final int TREND_PAGE_SIZE = 500;
    private static final int ROUND_TREND_MAX_LIMIT = 200;
    private static final int TOP_ERROR_N = 15;
    private static final int SUGGESTION_CHARS = 10;
    /** 专项训练包阈值：准确率低于该值优先补准确率，否则速度低于该值优先提速 */
    private static final double PACK_ACCURACY_THRESHOLD = 92.0;
    private static final double PACK_SPEED_THRESHOLD = 180.0;
    private static final int PACK_FOCUS_LIMIT = 5;
    private static final ZoneId DEFAULT_ZONE = ZoneId.systemDefault();

    private final GameRecordQueryService gameRecordQueryService;
    private final CharacterStatsRepository characterStatsRepository;

    public StatsServiceImpl(GameRecordQueryService gameRecordQueryService,
                            CharacterStatsRepository characterStatsRepository) {
        this.gameRecordQueryService = gameRecordQueryService;
        this.characterStatsRepository = characterStatsRepository;
    }

    @Override
    public TypingBehaviorDTO analyzeTypingBehavior(Integer userId) {
        List<GameRecord> records = gameRecordQueryService.findRecentByUser(userId, TREND_PAGE_SIZE);
        List<CharacterStats> charStats = characterStatsRepository.findByUserId(userId);

        double avgSpeed = records.stream().mapToDouble(r -> toDouble(r.getAvgSpeed())).average().orElse(0);
        double avgAccuracy = records.stream().mapToDouble(r -> toDouble(r.getAvgAccuracy())).average().orElse(0);
        int totalChars = records.stream().mapToInt(r -> nullSafeInt(r.getTotalChars())).sum();
        int totalErrors = records.stream().mapToInt(r -> nullSafeInt(r.getTotalChars()) - nullSafeInt(r.getCorrectChars())).sum();
        List<Double> recentSpeeds = records.stream().map(r -> toDouble(r.getAvgSpeed())).limit(30).collect(Collectors.toList());
        Map<String, Integer> errorByType = new HashMap<>();
        for (CharacterStats cs : charStats) {
            if (nullSafeInt(cs.getErrorCount()) > 0) {
                errorByType.merge(cs.getCharType() == null ? "other" : cs.getCharType(), cs.getErrorCount(), Integer::sum);
            }
        }
        List<TypingBehaviorDTO.CharErrorItem> topErrors = characterStatsRepository
                .findByUserIdOrderByErrorCountDesc(userId, PageRequest.of(0, TOP_ERROR_N))
                .stream()
                .map(cs -> new TypingBehaviorDTO.CharErrorItem(cs.getCharValue(), cs.getErrorCount(), toDoubleOrNull(cs.getAverageAccuracy())))
                .collect(Collectors.toList());

        double speedStdDev = 0;
        if (!recentSpeeds.isEmpty()) {
            double avgSpeedFinal = avgSpeed;
            speedStdDev = Math.sqrt(recentSpeeds.stream().mapToDouble(s -> Math.pow(s - avgSpeedFinal, 2)).average().orElse(0));
        }
        return TypingBehaviorDTO.builder()
                .avgSpeed(round(avgSpeed, 1))
                .speedStdDev(round(speedStdDev, 2))
                .avgAccuracy(round(avgAccuracy, 1))
                .totalGames(records.size())
                .totalChars(totalChars)
                .totalErrors(Math.max(0, totalErrors))
                .errorDistributionByType(errorByType)
                .topErrorChars(topErrors)
                .recentSpeeds(recentSpeeds)
                .build();
    }

    @Override
    public List<TrendPointDTO> getProgressTrend(Integer userId, String period) {
        return buildTrendFromRecords(userId, normalizeTimeRange(period));
    }

    @Override
    public TrainingSuggestionDTO getTrainingSuggestions(Integer userId) {
        List<CharacterStats> weak = characterStatsRepository.findByUserIdOrderByAverageAccuracyAsc(userId, PageRequest.of(0, SUGGESTION_CHARS));
        List<GameRecord> recent = gameRecordQueryService.findRecentByUser(userId, 20);
        double recentAccuracy = recent.stream().mapToDouble(r -> toDouble(r.getAvgAccuracy())).average().orElse(0);
        double recentSpeed = recent.stream().mapToDouble(r -> toDouble(r.getAvgSpeed())).average().orElse(0);
        List<TrainingSuggestionDTO.CharSuggestionItem> focus = weak.stream()
                .map(cs -> new TrainingSuggestionDTO.CharSuggestionItem(cs.getCharValue(), cs.getErrorCount(), toDoubleOrNull(cs.getAverageAccuracy()), cs.getCharType()))
                .collect(Collectors.toList());
        String summary = focus.isEmpty()
                ? "暂无易错字符数据，多玩几局后会给出针对性建议。"
                : "建议重点练习以下字符：" + focus.stream().map(TrainingSuggestionDTO.CharSuggestionItem::getCharacter).limit(5).collect(Collectors.joining("、"));
        return TrainingSuggestionDTO.builder()
                .focusChars(focus)
                .suggestedMode("endless")
                .summary(summary)
                .recentAccuracy(round(recentAccuracy, 1))
                .recentSpeed(round(recentSpeed, 1))
                .build();
    }

    @Override
    public TrainingPackDTO getTrainingPack(Integer userId) {
        // 复用训练建议的近期口径（最近 20 局 + 易错字符前 10），再确定性拆成 3 节计划
        TrainingSuggestionDTO suggestion = getTrainingSuggestions(userId);
        double accuracy = suggestion.getRecentAccuracy() == null ? 0 : suggestion.getRecentAccuracy();
        double speed = suggestion.getRecentSpeed() == null ? 0 : suggestion.getRecentSpeed();
        List<String> focusChars = suggestion.getFocusChars() == null
                ? List.of()
                : suggestion.getFocusChars().stream()
                        .map(TrainingSuggestionDTO.CharSuggestionItem::getCharacter)
                        .filter(character -> character != null && !character.isBlank())
                        .limit(PACK_FOCUS_LIMIT)
                        .toList();

        String goalType;
        String title;
        String summary;
        List<TrainingPackDTO.Session> sessions;
        if (accuracy <= 0) {
            goalType = "BASELINE";
            title = "起步专项包";
            summary = "暂无近期对局，先完成 3 节基础训练建立基线；系统会随数据积累自动调整目标。";
            sessions = List.of(
                    session(1, "起步热身", "先完成 3 局，熟悉指法与节奏，不追求速度", 3, 90.0, List.of()),
                    session(2, "基础巩固", "放慢速度保证准确，把准确率稳定在 92%", 5, 92.0, List.of()),
                    session(3, "稳定收尾", "保持节奏完成 3 局，目标准确率 95%", 3, 95.0, List.of()));
        } else {
            double baseTarget = Math.min(99.0, round(accuracy + 2, 1));
            double warmupTarget = Math.min(99.0, round(accuracy + 1, 1));
            if (accuracy < PACK_ACCURACY_THRESHOLD) {
                goalType = "ACCURACY";
                title = "准确率专项包";
                summary = String.format("最近 20 局平均准确率 %.1f%%，低于 %.0f%%；本包以降低错误率为第一目标。",
                        accuracy, PACK_ACCURACY_THRESHOLD);
            } else if (speed > 0 && speed < PACK_SPEED_THRESHOLD) {
                goalType = "SPEED";
                title = "速度专项包";
                summary = String.format("最近 20 局平均准确率 %.1f%%、平均速度 %.1f 字符/分；在守住准确率的前提下提速。",
                        accuracy, speed);
            } else {
                goalType = "CONSISTENCY";
                title = "稳定性专项包";
                summary = String.format("最近 20 局平均准确率 %.1f%%、平均速度 %.1f 字符/分；通过弱点字符与节奏训练减少波动。",
                        accuracy, speed);
            }
            if (!focusChars.isEmpty()) {
                summary = summary + " 重点字符：" + String.join("、", focusChars) + "。";
            }
            sessions = List.of(
                    session(1, "热身找节奏",
                            String.format("用 3 局唤醒手感，目标准确率不低于 %.1f%%", warmupTarget),
                            3, warmupTarget, List.of()),
                    session(2, "弱点突破",
                            String.format("围绕重点字符完成 5 局，目标准确率 %.1f%%", baseTarget),
                            5, baseTarget, focusChars),
                    session(3, "稳定冲刺",
                            String.format("完成 3 局检验稳定性，目标保持 %.1f%% 以上", baseTarget),
                            3, baseTarget, List.of()));
        }

        int targetGames = sessions.stream().mapToInt(TrainingPackDTO.Session::getTargetGames).sum();
        return TrainingPackDTO.builder()
                .goalType(goalType)
                .title(title)
                .summary(summary)
                .suggestedMode("endless")
                .focusChars(focusChars)
                .targetGames(targetGames)
                .sessions(sessions)
                .build();
    }

    private static TrainingPackDTO.Session session(int index, String title, String description,
                                                   int targetGames, double targetAccuracy, List<String> focusChars) {
        return TrainingPackDTO.Session.builder()
                .index(index)
                .title(title)
                .description(description)
                .targetGames(targetGames)
                .targetAccuracy(targetAccuracy)
                .focusChars(focusChars)
                .build();
    }

    @Override
    public List<TrendPointDTO> getTrendData(Integer userId, String timeRange) {
        return buildTrendFromRecords(userId, normalizeTimeRange(timeRange));
    }

    @Override
    public List<TrendPointDTO> getSpeedTrend(Integer userId, String timeRange) {
        return getTrendData(userId, timeRange);
    }

    @Override
    public List<TrendPointDTO> getAccuracyTrend(Integer userId, String timeRange) {
        return getTrendData(userId, timeRange);
    }

    @Override
    public List<RoundTrendPointDTO> getRoundTrend(Integer userId, String timeRange, int limit) {
        int capped = Math.max(1, Math.min(limit, ROUND_TREND_MAX_LIMIT));
        DateRange range = resolveRange(normalizeTimeRange(timeRange));
        List<GameRecord> records = gameRecordQueryService.findRecentByUserAndCreateTimeBetween(
                userId, range.start(), range.end(), capped);
        List<RoundTrendPointDTO> points = records.stream()
                .filter(record -> record.getCreateTime() != null)
                .map(record -> new RoundTrendPointDTO(
                        record.getRecordId(),
                        record.getCreateTime().toInstant().toString(),
                        record.getGameMode(),
                        round(toDouble(record.getAvgSpeed()), 1),
                        round(toDouble(record.getPeakSpeed()), 1),
                        round(toDouble(record.getAvgAccuracy()), 1),
                        round(toDouble(record.getPeakAccuracy()), 1),
                        Math.max(0, nullSafeInt(record.getTotalChars()) - nullSafeInt(record.getCorrectChars()))))
                .sorted(Comparator.comparing(RoundTrendPointDTO::getPlayedAt))
                .collect(Collectors.toList());
        return points;
    }

    @Override
    public ErrorComparisonDTO getErrorComparison(Integer userId) {
        LocalDate now = LocalDate.now(DEFAULT_ZONE);
        LocalDate thisWeekStart = now.minusDays(6);
        LocalDate lastWeekStart = now.minusDays(13);
        List<GameRecord> thisWeek = gameRecordQueryService.findByUserAndCreateTimeBetween(userId, atStartOfDay(thisWeekStart), atEndOfDay(now));
        List<GameRecord> lastWeek = gameRecordQueryService.findByUserAndCreateTimeBetween(userId, atStartOfDay(lastWeekStart), atStartOfDay(thisWeekStart));
        int thisWeekErrors = countErrors(thisWeek);
        int lastWeekErrors = countErrors(lastWeek);
        int change = thisWeekErrors - lastWeekErrors;
        double changeRate = lastWeekErrors == 0 ? (thisWeekErrors == 0 ? 0 : 1) : (double) change / lastWeekErrors;
        List<ErrorComparisonDTO.CharErrorItem> top = characterStatsRepository.findByUserIdOrderByErrorCountDesc(userId, PageRequest.of(0, 10))
                .stream()
                .map(cs -> new ErrorComparisonDTO.CharErrorItem(cs.getCharValue(), cs.getErrorCount(), toDoubleOrNull(cs.getAverageAccuracy())))
                .collect(Collectors.toList());
        return ErrorComparisonDTO.builder()
                .thisWeekErrors(thisWeekErrors)
                .lastWeekErrors(lastWeekErrors)
                .change(change)
                .changeRate(round(changeRate, 2))
                .thisWeekTopErrors(top)
                .lastWeekTopErrors(top)
                .build();
    }

    @Override
    public PeriodComparisonDTO getPeriodComparison(Integer userId, String period) {
        // 滚动窗口：本周=近 7 天、本月=近 30 天；上一周期取紧邻的等长窗口，保证两期口径完全对称
        String normalized = "month".equalsIgnoreCase(period == null ? "" : period) ? "month" : "week";
        int windowDays = "month".equals(normalized) ? 30 : 7;
        LocalDate currentEndDay = LocalDate.now(DEFAULT_ZONE);
        LocalDate currentStartDay = currentEndDay.minusDays(windowDays - 1);
        LocalDate previousEndDay = currentStartDay.minusDays(1);
        LocalDate previousStartDay = previousEndDay.minusDays(windowDays - 1);

        PeriodAggregate current = aggregate(gameRecordQueryService.findByUserAndCreateTimeBetween(
                userId, atStartOfDay(currentStartDay), atEndOfDay(currentEndDay)));
        PeriodAggregate previous = aggregate(gameRecordQueryService.findByUserAndCreateTimeBetween(
                userId, atStartOfDay(previousStartDay), atEndOfDay(previousEndDay)));

        boolean month = "month".equals(normalized);
        return PeriodComparisonDTO.builder()
                .period(normalized)
                .currentLabel(month ? "本月（近 30 天）" : "本周（近 7 天）")
                .previousLabel(month ? "上一周期（前 30 天）" : "上一周期（前 7 天）")
                .currentStartDate(currentStartDay.toString())
                .currentEndDate(currentEndDay.toString())
                .previousStartDate(previousStartDay.toString())
                .previousEndDate(previousEndDay.toString())
                .currentGames(current.games())
                .previousGames(previous.games())
                .currentAvgSpeed(round(current.avgSpeed(), 1))
                .previousAvgSpeed(round(previous.avgSpeed(), 1))
                .currentAvgAccuracy(round(current.avgAccuracy(), 1))
                .previousAvgAccuracy(round(previous.avgAccuracy(), 1))
                .currentErrors(current.errors())
                .previousErrors(previous.errors())
                .currentBestScore(current.bestScore())
                .previousBestScore(previous.bestScore())
                .speedDelta(round(current.avgSpeed() - previous.avgSpeed(), 1))
                .accuracyDelta(round(current.avgAccuracy() - previous.avgAccuracy(), 1))
                .errorsDelta(current.errors() - previous.errors())
                .gamesDelta(current.games() - previous.games())
                .bestScoreDelta(current.bestScore() - previous.bestScore())
                .build();
    }

    /** 单期聚合：空窗口返回全 0，避免把「无对局」误当成缺失值让前端展示空白。 */
    private static PeriodAggregate aggregate(List<GameRecord> records) {
        if (records == null || records.isEmpty()) {
            return new PeriodAggregate(0, 0, 0, 0, 0);
        }
        double avgSpeed = records.stream().mapToDouble(r -> toDouble(r.getAvgSpeed())).average().orElse(0);
        double avgAccuracy = records.stream().mapToDouble(r -> toDouble(r.getAvgAccuracy())).average().orElse(0);
        int bestScore = records.stream().mapToInt(r -> nullSafeInt(r.getTotalScore())).max().orElse(0);
        return new PeriodAggregate(records.size(), avgSpeed, avgAccuracy, countErrors(records), bestScore);
    }

    private record PeriodAggregate(int games, double avgSpeed, double avgAccuracy, int errors, int bestScore) {
    }

    private List<TrendPointDTO> buildTrendFromRecords(Integer userId, String range) {
        DateRange window = resolveRange(range);
        List<GameRecord> records = gameRecordQueryService.findByUserAndCreateTimeBetween(userId, window.start(), window.end());
        if (records.isEmpty()) return Collections.emptyList();

        Map<String, List<GameRecord>> grouped = new LinkedHashMap<>();
        for (GameRecord record : records) {
            if (record.getCreateTime() == null) continue;
            LocalDate day = record.getCreateTime().toInstant().atZone(DEFAULT_ZONE).toLocalDate();
            String key = switch (range) {
                case "month" -> day.with(java.time.DayOfWeek.MONDAY).toString();
                case "year" -> day.getYear() + "-" + String.format("%02d", day.getMonthValue());
                default -> day.toString();
            };
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(record);
        }
        List<TrendPointDTO> result = new ArrayList<>();
        grouped.forEach((label, list) -> result.add(new TrendPointDTO(
                label,
                round(list.stream().mapToDouble(r -> toDouble(r.getAvgSpeed())).average().orElse(0), 1),
                round(list.stream().mapToDouble(r -> toDouble(r.getPeakSpeed())).max().orElse(0), 1),
                round(list.stream().mapToDouble(r -> toDouble(r.getAvgAccuracy())).average().orElse(0), 1),
                round(list.stream().mapToDouble(r -> toDouble(r.getPeakAccuracy())).max().orElse(0), 1),
                list.size(),
                countErrors(list)
        )));
        result.sort(Comparator.comparing(TrendPointDTO::getLabel));
        return result;
    }

    /** 时间范围归一化为闭区间窗口；聚合趋势与逐局序列共用同一口径，避免两个视图边界不一致。 */
    private DateRange resolveRange(String range) {
        LocalDate end = LocalDate.now(DEFAULT_ZONE);
        LocalDate start = switch (range) {
            case "3days" -> end.minusDays(2);
            case "month" -> end.minusDays(29);
            case "year" -> end.minusDays(364);
            default -> end.minusDays(6);
        };
        return new DateRange(atStartOfDay(start), atEndOfDay(end));
    }

    private record DateRange(Date start, Date end) {
    }

    private String normalizeTimeRange(String timeRange) {
        if (timeRange == null) return "week";
        return switch (timeRange.toLowerCase()) {
            case "3days", "three-days" -> "3days";
            case "month" -> "month";
            case "year", "all" -> "year";
            default -> "week";
        };
    }

    private static int countErrors(List<GameRecord> records) {
        return Math.max(0, records.stream().mapToInt(r -> nullSafeInt(r.getTotalChars()) - nullSafeInt(r.getCorrectChars())).sum());
    }

    private static int nullSafeInt(Integer value) {
        return value == null ? 0 : value;
    }

    private static double toDouble(BigDecimal value) {
        return value == null ? 0 : value.doubleValue();
    }

    private static Double toDoubleOrNull(BigDecimal value) {
        return value == null ? null : value.doubleValue();
    }

    private static Date atStartOfDay(LocalDate day) {
        return Date.from(day.atStartOfDay(DEFAULT_ZONE).toInstant());
    }

    private static Date atEndOfDay(LocalDate day) {
        return Date.from(day.atTime(23, 59, 59, 999_999_999).atZone(DEFAULT_ZONE).toInstant());
    }

    private static double round(double value, int scale) {
        return BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_UP).doubleValue();
    }
}
