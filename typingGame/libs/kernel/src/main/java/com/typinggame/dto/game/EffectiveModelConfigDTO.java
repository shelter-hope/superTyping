package com.typinggame.dto.game;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 数学模型生效参数视图：平台常量 → 模式参数 → 用户参数逐级合并后的只读结果。
 *
 * <p>字段为 NULL 表示该层与更低层都未配置，调用方需按规则默认值处理（与难度引擎语义一致）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EffectiveModelConfigDTO {
    /** 模式初始难度。 */
    private BigDecimal initDifficulty;
    /** 用户上一轮难度，冷启动为 NULL。 */
    private BigDecimal lastDifficulty;
    /** 用户上次参数调整时间，用于时间衰减。 */
    private Date lastAdjustTime;
    private BigDecimal maxAdjustRatio;
    private BigDecimal smoothAdjustCoeff;
    private Integer consecutiveMismatchRound;
    private Boolean fatigueBufferFlag;
    private Boolean progressSpeedFlag;
    private Boolean rollbackFlag;
    private BigDecimal weightRealAccuracy;
    private BigDecimal weightRealSpeed;
    private BigDecimal weightCharErrorRate;
    private BigDecimal weightHistoryAccuracy;
    private BigDecimal weightHistoryPeakSpeed;
    private BigDecimal weightErrorCharRatio;
    private BigDecimal weightCurrentRound;
    /** 平台最大参考速度（字符/分钟）。 */
    private BigDecimal maxReferenceSpeed;
    /** 平台参考峰值速度（字符/分钟）。 */
    private BigDecimal refPeakSpeed;
    /** 怪物通用边界。 */
    private BigDecimal minSpeed;
    private BigDecimal maxSpeed;
    private Integer minStrLength;
    private Integer maxStrLength;
}
