package com.typinggame.dto.game;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 指定用户在指定模式下的生效配置视图（只读）。
 *
 * <p>用于运营/客服排查「为什么这个用户是这样」，不做写入；
 * {@code sources} 标注每个关键字段最终命中的层级（USER/MODE/PLATFORM/DEFAULT）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EffectiveGameConfigDTO {
    private String gameMode;
    private List<String> charTypes;
    /** 首轮怪物数量：用户 → 模式 → 内置默认 3。 */
    private Integer monsterInitNum;
    /** 怪物类型占比：用户 → 模式 → 空配置。 */
    private Map<String, BigDecimal> monsterTypePro;
    /** 模式专属难度增长系数，仅模式层提供。 */
    private BigDecimal modeK0;
    private EffectiveModelConfigDTO model;
    /** 字段名 → 生效层级；模型字段按原字段名平铺，其余为 charTypes/monsterInitNum/monsterTypePro/modeK0 等。 */
    private Map<String, String> sources;
    /** 当前用户命中的难度/遗传规则版本，含灰度。 */
    private Integer difficultyVersion;
    private Integer geneticVersion;
    private BigDecimal targetAccuracy;
}
