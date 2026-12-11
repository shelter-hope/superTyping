package com.typinggame.dto.stats;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 单局复盘对比：本局 vs 本人同模式历史 vs 同水平（准确率相近）玩家。
 * 历史口径为本人同模式、当前记录之前的全部记录（最多取最近 500 局）；
 * 同水平口径为近 30 天、同模式、准确率相差不超过 {@code peerAccuracyBand} 个百分点的其他玩家记录。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RoundComparisonDTO {

    private Integer recordId;
    private String gameMode;
    private Integer currentScore;
    private BigDecimal currentAvgSpeed;
    private BigDecimal currentAvgAccuracy;

    /** 本人同模式历史（不含本局） */
    private Integer historyGames;
    private BigDecimal historyAvgScore;
    private BigDecimal historyAvgSpeed;
    private BigDecimal historyAvgAccuracy;
    private Integer historyBestScore;
    private BigDecimal historyBestSpeed;
    private BigDecimal historyBestAccuracy;

    /** 同水平玩家（准确率相近、近 30 天、排除本人） */
    private Long peerGames;
    private BigDecimal peerAvgScore;
    private BigDecimal peerAvgSpeed;
    private BigDecimal peerAvgAccuracy;
    private BigDecimal peerAccuracyBand;
}
