package com.typinggame.dto.stats;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 跨周期对比报告：本周/本月对比上一等长周期（滚动窗口）。
 * 两期口径完全一致：平均速度/准确率按场次取均值，错字为「总字符 - 正确字符」，
 * delta 一律为「本期 - 上期」，无数据的一侧按 0 参与计算，便于前端直接展示涨跌。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PeriodComparisonDTO {

    /** 归一化后的周期：week / month */
    private String period;
    private String currentLabel;
    private String previousLabel;

    /** 窗口起止日（含边界，yyyy-MM-dd，按服务端时区） */
    private String currentStartDate;
    private String currentEndDate;
    private String previousStartDate;
    private String previousEndDate;

    private Integer currentGames;
    private Integer previousGames;
    private Double currentAvgSpeed;
    private Double previousAvgSpeed;
    private Double currentAvgAccuracy;
    private Double previousAvgAccuracy;
    private Integer currentErrors;
    private Integer previousErrors;
    private Integer currentBestScore;
    private Integer previousBestScore;

    /** 涨跌：本期 - 上期；速度/准确率保留 1 位小数 */
    private Double speedDelta;
    private Double accuracyDelta;
    private Integer errorsDelta;
    private Integer gamesDelta;
    private Integer bestScoreDelta;
}
