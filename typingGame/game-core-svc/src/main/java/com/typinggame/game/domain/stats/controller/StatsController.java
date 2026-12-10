package com.typinggame.game.domain.stats.controller;

import com.typinggame.dto.stats.ErrorComparisonDTO;
import com.typinggame.dto.stats.KeyConfusionPairDTO;
import com.typinggame.dto.stats.RoundTrendPointDTO;
import com.typinggame.dto.stats.TrainingSuggestionDTO;
import com.typinggame.dto.stats.TrendPointDTO;
import com.typinggame.dto.stats.TypingBehaviorDTO;
import com.typinggame.game.domain.stats.service.KeyConfusionService;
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

    public StatsController(StatsService statsService, KeyConfusionService keyConfusionService) {
        this.statsService = statsService;
        this.keyConfusionService = keyConfusionService;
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

    @GetMapping("/error-comparison")
    public ResponseEntity<ResultMessage<ErrorComparisonDTO>> getErrorComparison(@RequestParam("userId") Integer userId) {
        ensureSelf(userId);
        return ResponseEntity.ok(ResultMessage.success(statsService.getErrorComparison(userId)));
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
