package com.typinggame.game.domain.stats.service;

import com.typinggame.dto.stats.ErrorComparisonDTO;
import com.typinggame.dto.stats.PeriodComparisonDTO;
import com.typinggame.dto.stats.RoundTrendPointDTO;
import com.typinggame.dto.stats.TrainingPackDTO;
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

    /** 跨周期对比：本周/本月与上一等长周期的场次、速度、准确率、错字与最佳积分对比。 */
    PeriodComparisonDTO getPeriodComparison(Integer userId, String period);

    /** 专项训练包：依据最近 20 局与易错字符生成 3 节确定性训练计划（不持久化）。 */
    TrainingPackDTO getTrainingPack(Integer userId);
}
