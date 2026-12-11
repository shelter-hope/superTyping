package com.typinggame.game.domain.model.service;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;
import java.util.Map;

/**
 * 用户 + 模式维度解析后的数学模型生效参数快照（平台常量 → 模式参数 → 用户参数）。
 *
 * <p>只读值对象，不落库；{@code sources} 记录每个字段最终来自哪一层（USER/MODE/PLATFORM/DEFAULT），
 * 便于难度投影排障，也避免调用方各自重复实现合并逻辑。
 */
@Data
@Builder
public class ModelConfigSnapshot {
    /** 模式初始难度；模式行不存在时取模型默认值。 */
    private BigDecimal initDifficulty;
    /** 用户上一轮难度，未产生过对局时为 null。 */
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
    /** 平台模型常量（可空，调用方按规则默认值回落）。 */
    private BigDecimal maxReferenceSpeed;
    private BigDecimal refPeakSpeed;
    /** 平台怪物通用边界（可空，调用方按内置默认值回落）。 */
    private BigDecimal minSpeed;
    private BigDecimal maxSpeed;
    private Integer minStrLength;
    private Integer maxStrLength;
    /** 字段名 → 生效层级，仅记录关键字段。 */
    private Map<String, String> sources;
}
