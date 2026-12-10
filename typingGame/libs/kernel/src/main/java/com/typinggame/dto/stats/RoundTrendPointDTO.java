package com.typinggame.dto.stats;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 逐局趋势点：趋势页「逐局」视图使用的单场对局序列（不聚合）。
 * 与 {@link TrendPointDTO} 区分：label 由 playedAt 承担排序与展示，gameCount 恒为 1 故不下发。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RoundTrendPointDTO {
    /** 对局记录 id，便于后续跳转单局复盘 */
    private Integer recordId;
    /** 对局结束时间，ISO-8601（UTC），前端按本地时区格式化 */
    private String playedAt;
    /** 对局模式（客户端模式名） */
    private String gameMode;
    /** 本局平均速度（字符/分钟） */
    private Double avgSpeed;
    /** 本局峰值速度 */
    private Double peakSpeed;
    /** 本局平均准确率（%） */
    private Double avgAccuracy;
    /** 本局峰值准确率（%） */
    private Double peakAccuracy;
    /** 本局错字总数 */
    private Integer errorCount;
}
