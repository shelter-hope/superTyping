package com.typinggame.user.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 训练目标与当前进度出参：进度按周期内 user_daily_stats 实时聚合，accuracy 为按场次加权的平均值（%）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TrainingGoalView {

    private Integer goalId;
    private String periodType;
    private Integer targetGames;
    private BigDecimal targetAccuracy;
    private LocalDate startDate;
    private LocalDate endDate;
    private String status;

    /** 周期总天数 / 已过天数（含今天）/ 剩余天数 */
    private Integer daysTotal;
    private Integer daysElapsed;
    private Integer daysLeft;

    /** 周期内已完成对局数 */
    private Integer gamesDone;
    /** 周期内按场次加权的平均准确率（%）；无对局时为 null */
    private BigDecimal accuracy;
    /** 对局数进度百分比，0–100 */
    private Integer gamesProgressPercent;

    private Boolean gamesAchieved;
    /** 目标准确率达成情况；未设准确率目标或无对局数据时为 null */
    private Boolean accuracyAchieved;
    /** 对局数目标与准确率目标同时达成 */
    private Boolean achieved;
}
