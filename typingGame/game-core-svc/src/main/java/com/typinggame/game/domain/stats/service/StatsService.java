package com.typinggame.game.domain.stats.service;

import com.typinggame.dto.stats.ErrorComparisonDTO;
import com.typinggame.dto.stats.RoundTrendPointDTO;
import com.typinggame.dto.stats.TrainingSuggestionDTO;
import com.typinggame.dto.stats.TrendPointDTO;
import com.typinggame.dto.stats.TypingBehaviorDTO;

import java.util.List;

/**
 * 领域服务接口。
 */
public interface StatsService {
    TypingBehaviorDTO analyzeTypingBehavior(Integer userId);

    List<TrendPointDTO> getProgressTrend(Integer userId, String period);

    TrainingSuggestionDTO getTrainingSuggestions(Integer userId);

    List<TrendPointDTO> getTrendData(Integer userId, String timeRange);

    List<TrendPointDTO> getSpeedTrend(Integer userId, String timeRange);

    List<TrendPointDTO> getAccuracyTrend(Integer userId, String timeRange);

    /** 逐局序列：按时间范围取最近 limit 局（升序返回），供趋势页「逐局」视图。 */
    List<RoundTrendPointDTO> getRoundTrend(Integer userId, String timeRange, int limit);

    ErrorComparisonDTO getErrorComparison(Integer userId);
}
