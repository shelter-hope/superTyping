package com.typinggame.game.domain.stats.controller;

import com.typinggame.dto.stats.ErrorComparisonDTO;
import com.typinggame.dto.stats.KeyConfusionPairDTO;
import com.typinggame.dto.stats.PeriodComparisonDTO;
import com.typinggame.dto.stats.RoundComparisonDTO;
import com.typinggame.dto.stats.RoundTrendPointDTO;
import com.typinggame.dto.stats.TrainingPackDTO;
import com.typinggame.dto.stats.TrainingSuggestionDTO;
import com.typinggame.dto.stats.TrendPointDTO;
import com.typinggame.dto.stats.TypingBehaviorDTO;
import com.typinggame.game.domain.stats.service.KeyConfusionService;
import com.typinggame.game.domain.stats.service.RoundComparisonService;
import com.typinggame.game.domain.stats.service.StatsService;
import com.typinggame.vo.ResultMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 训练统计公开 API：趋势、行为、错误对比、按键混淆与建议。
 * 仅允许查看本人数据（越权抛 AccessDenied）；出站为 stats DTO。
 */
@RestController
@RequestMapping("/api/v1/stats")
public class StatsController {

    private final StatsService statsService;
    private final KeyConfusionService keyConfusionService;
    private final RoundComparisonService roundComparisonService;

    public StatsController(StatsService statsService, KeyConfusionService keyConfusionService,
                           RoundComparisonService roundComparisonService) {
        this.statsService = statsService;
        this.keyConfusionService = keyConfusionService;
        this.roundComparisonService = roundComparisonService;
    }

    @GetMapping("/typing-behavior/{userId}")
    public ResponseEntity<ResultMessage<TypingBehaviorDTO>> analyzeTypingBehavior(@PathVariable("userId") Integer userId) {
        ensureSelf(userId);
        return ResponseEntity.ok(ResultMessage.success(statsService.analyzeTypingBehavior(userId)));
    }

    @GetMapping("/progress-trend")
    public ResponseEntity<ResultMessage<List<TrendPointDTO>>> getProgressTrend(
            @RequestParam("userId") Integer userId,
            @RequestParam(value = "period", defaultValue = "week") String period) {
        ensureSelf(userId);
        return ResponseEntity.ok(ResultMessage.success(statsService.getProgressTrend(userId, period)));
    }

    @GetMapping("/training-suggestions/{userId}")
    public ResponseEntity<ResultMessage<TrainingSuggestionDTO>> getTrainingSuggestions(@PathVariable("userId") Integer userId) {
        ensureSelf(userId);
        return ResponseEntity.ok(ResultMessage.success(statsService.getTrainingSuggestions(userId)));
    }

    @GetMapping("/trend")
    public ResponseEntity<ResultMessage<List<TrendPointDTO>>> getTrendData(
            @RequestParam("userId") Integer userId,
            @RequestParam(value = "timeRange", defaultValue = "week") String timeRange) {
        ensureSelf(userId);
        return ResponseEntity.ok(ResultMessage.success(statsService.getTrendData(userId, timeRange)));
    }

    @GetMapping("/speed-trend")
    public ResponseEntity<ResultMessage<List<TrendPointDTO>>> getSpeedTrend(
            @RequestParam("userId") Integer userId,
            @RequestParam(value = "timeRange", defaultValue = "week") String timeRange) {
        ensureSelf(userId);
        return ResponseEntity.ok(ResultMessage.success(statsService.getSpeedTrend(userId, timeRange)));
    }

    @GetMapping("/accuracy-trend")
    public ResponseEntity<ResultMessage<List<TrendPointDTO>>> getAccuracyTrend(
            @RequestParam("userId") Integer userId,
            @RequestParam(value = "timeRange", defaultValue = "week") String timeRange) {
        ensureSelf(userId);
        return ResponseEntity.ok(ResultMessage.success(statsService.getAccuracyTrend(userId, timeRange)));
    }

    /**
     * 逐局趋势序列（趋势页「逐局」视图）：按时间范围取最近 limit 局，时间升序。
     * 鉴权同其他统计接口：仅本人可查；limit 上限由服务层收敛，避免无界查询。
     */
    @GetMapping("/round-trend")
    public ResponseEntity<ResultMessage<List<RoundTrendPointDTO>>> getRoundTrend(
            @RequestParam("userId") Integer userId,
            @RequestParam(value = "timeRange", defaultValue = "week") String timeRange,
            @RequestParam(value = "limit", defaultValue = "50") int limit) {
        ensureSelf(userId);
        return ResponseEntity.ok(ResultMessage.success(statsService.getRoundTrend(userId, timeRange, limit)));
    }

    /** 专项训练包：本人近期指标派生 3 节训练计划；仅本人可查，不写库。 */
    @GetMapping("/training-pack")
    public ResponseEntity<ResultMessage<TrainingPackDTO>> getTrainingPack(@RequestParam("userId") Integer userId) {
        ensureSelf(userId);
        return ResponseEntity.ok(ResultMessage.success(statsService.getTrainingPack(userId)));
    }

    @GetMapping("/error-comparison")
    public ResponseEntity<ResultMessage<ErrorComparisonDTO>> getErrorComparison(@RequestParam("userId") Integer userId) {
        ensureSelf(userId);
        return ResponseEntity.ok(ResultMessage.success(statsService.getErrorComparison(userId)));
    }

    /** 跨周期对比报告：本周/本月与上一等长周期的核心指标对比；仅本人可查，period 非 month 一律按 week 处理。 */
    @GetMapping("/period-comparison")
    public ResponseEntity<ResultMessage<PeriodComparisonDTO>> getPeriodComparison(
            @RequestParam("userId") Integer userId,
            @RequestParam(value = "period", defaultValue = "week") String period) {
        ensureSelf(userId);
        return ResponseEntity.ok(ResultMessage.success(statsService.getPeriodComparison(userId, period)));
    }

    /** 结算页复盘对比：本局 vs 本人同模式历史 vs 同水平（准确率相近）玩家；仅限本人对局。 */
    @GetMapping("/round-comparison")
    public ResponseEntity<ResultMessage<RoundComparisonDTO>> getRoundComparison(
            @RequestParam("recordId") Integer recordId) {
        return ResponseEntity.ok(ResultMessage.success(
                roundComparisonService.getComparison(getCurrentUserId(), recordId)));
    }

    /** 个人页「最常打错的键」：按累计次数降序返回混淆对 */
    @GetMapping("/key-confusion")
    public ResponseEntity<ResultMessage<List<KeyConfusionPairDTO>>> getKeyConfusion(
            @RequestParam("userId") Integer userId,
            @RequestParam(value = "limit", defaultValue = "5") int limit) {
        ensureSelf(userId);
        return ResponseEntity.ok(ResultMessage.success(keyConfusionService.getTopConfusions(userId, limit)));
    }

    private Integer getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return Integer.parseInt(authentication.getName());
    }

    private void ensureSelf(Integer userId) {
        if (userId == null || !userId.equals(getCurrentUserId())) {
            throw new AccessDeniedException("只能查询本人的统计数据");
        }
    }
}
