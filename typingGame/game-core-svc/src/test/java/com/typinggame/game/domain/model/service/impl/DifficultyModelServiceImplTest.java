package com.typinggame.game.domain.model.service.impl;

import com.typinggame.dto.game.GameAdjustParam;
import com.typinggame.enums.GameMode;
import com.typinggame.game.domain.game.service.rule.DifficultyRule;
import com.typinggame.game.domain.game.service.rule.RuleConfigProvider;
import com.typinggame.game.domain.model.service.ModelConfigService;
import com.typinggame.game.domain.model.service.ModelConfigSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 难度投影护栏：验证「上一轮难度优先 → 时间衰减 → 模式初始难度 → 规则默认」的回退链，
 * 以及平台常量覆盖规则默认值时不回写共享规则对象。
 */
class DifficultyModelServiceImplTest {

    private final ModelConfigService modelConfigService = mock(ModelConfigService.class);
    private final RuleConfigProvider ruleConfigProvider = mock(RuleConfigProvider.class);
    private DifficultyModelServiceImpl service;
    private DifficultyRule rule;

    @BeforeEach
    void setUp() {
        service = new DifficultyModelServiceImpl(modelConfigService, ruleConfigProvider);
        rule = new DifficultyRule();
        when(ruleConfigProvider.difficultyFor(7)).thenReturn(rule);
        when(ruleConfigProvider.difficultyFor(null)).thenReturn(rule);
    }

    @Test
    void calculateUsesExplicitPreviousDifficultyAndConfiguredBounds() {
        when(modelConfigService.resolve(7, GameMode.ENDLESS_ADAPT))
                .thenReturn(snapshot(BigDecimal.valueOf(1.0), BigDecimal.valueOf(2.0), 2, 10,
                        null, null, null));

        GameAdjustParam param = service.calculate(7, GameMode.ENDLESS_ADAPT, 1, null, null, 0, 0.5);

        assertEquals(0, new BigDecimal("0.50").compareTo(param.getCurrentDifficulty()));
        assertEquals(0, new BigDecimal("1.44").compareTo(param.getMonsterSpeed()));
        assertEquals(6, param.getAvgStringLength());
        assertEquals(11, param.getMonsterCount());
        assertEquals(60, param.getNormalRatio());
        assertEquals(12, param.getAttackRatio());
        assertEquals(13, param.getEvasiveRatio());
        assertEquals(15, param.getSmartRatio());
        assertEquals(100, param.getNormalRatio() + param.getAttackRatio()
                + param.getEvasiveRatio() + param.getSmartRatio());
    }

    @Test
    void calculateWithoutPreviousDifficultyDecaysStoredDifficultyByElapsedDays() {
        // 上一轮 0.60，间隔整 2 天，默认每天衰减 5%，下限 0.8 → 0.60 × 0.9 = 0.54
        when(modelConfigService.resolve(7, GameMode.ENDLESS_ADAPT))
                .thenReturn(snapshot(null, null, null, null, BigDecimal.valueOf(0.60),
                        new Date(System.currentTimeMillis() - 2L * 86_400_000L), BigDecimal.valueOf(0.40)));

        GameAdjustParam param = service.calculate(7, GameMode.ENDLESS_ADAPT, 1, null, null, 0);

        assertEquals(0, new BigDecimal("0.54").compareTo(param.getCurrentDifficulty()));
    }

    @Test
    void calculateWithoutHistoryUsesModeInitialDifficulty() {
        when(modelConfigService.resolve(7, GameMode.ENDLESS_ADAPT))
                .thenReturn(snapshot(null, null, null, null, null, null, BigDecimal.valueOf(0.40)));

        GameAdjustParam param = service.calculate(7, GameMode.ENDLESS_ADAPT, 1, null, null, 0);

        assertEquals(0, new BigDecimal("0.40").compareTo(param.getCurrentDifficulty()));
    }

    @Test
    void calculateFallsBackToRuleInitialDifficultyWhenModeRowMissing() {
        when(modelConfigService.resolve(7, GameMode.ENDLESS_ADAPT))
                .thenReturn(snapshot(null, null, null, null, null, null, null));

        GameAdjustParam param = service.calculate(7, GameMode.ENDLESS_ADAPT, 1, null, null, 0);

        assertEquals(0, new BigDecimal("0.30").compareTo(param.getCurrentDifficulty()));
    }

    @Test
    void calculateClampsPreviousDifficultyToRuleBounds() {
        when(modelConfigService.resolve(7, GameMode.ENDLESS_ADAPT))
                .thenReturn(snapshot(null, null, null, null, null, null, null));

        GameAdjustParam param = service.calculate(7, GameMode.ENDLESS_ADAPT, 1, null, null, 0, 2.0);

        assertEquals(0, new BigDecimal("0.95").compareTo(param.getCurrentDifficulty()));
    }

    @Test
    void calculateRaisesDifficultyWhenAccuracyExceedsTarget() {
        when(modelConfigService.resolve(7, GameMode.ENDLESS_ADAPT))
                .thenReturn(snapshot(null, null, null, null, null, null, null));

        GameAdjustParam param = service.calculate(7, GameMode.ENDLESS_ADAPT, 5, 0.99, null, 0, 0.40);

        assertTrue(param.getCurrentDifficulty().doubleValue() > 0.40);
    }

    @Test
    void projectUsesGivenDifficultyWithoutRewritingIt() {
        when(modelConfigService.resolve(7, GameMode.LIMIT_TIME))
                .thenReturn(snapshot(null, null, null, null, null, null, null));

        GameAdjustParam param = service.project(7, GameMode.LIMIT_TIME, 3, 0.80);

        assertEquals(0, new BigDecimal("0.80").compareTo(param.getCurrentDifficulty()));
    }

    @Test
    void projectWithoutDifficultyUsesStoredDifficulty() {
        when(modelConfigService.resolve(7, GameMode.LIMIT_TIME))
                .thenReturn(snapshot(null, null, null, null, BigDecimal.valueOf(0.55), null, BigDecimal.valueOf(0.30)));

        GameAdjustParam param = service.project(7, GameMode.LIMIT_TIME, 3, null);

        assertEquals(0, new BigDecimal("0.55").compareTo(param.getCurrentDifficulty()));
    }

    @Test
    void projectFallsBackToBuiltInMonsterBoundsWhenConfigMissing() {
        when(modelConfigService.resolve(7, GameMode.LIMIT_TIME))
                .thenReturn(snapshot(null, null, null, null, null, null, null));

        GameAdjustParam param = service.project(7, GameMode.LIMIT_TIME, 9_999, 0.95);

        assertEquals(0, new BigDecimal("3.00").compareTo(param.getMonsterSpeed()));
        assertEquals(15, param.getAvgStringLength());
        assertEquals(25, param.getMonsterCount());
        assertEquals(35, param.getNormalRatio());
        assertEquals(20, param.getAttackRatio());
        assertEquals(20, param.getEvasiveRatio());
        assertEquals(25, param.getSmartRatio());
    }

    @Test
    void platformReferenceSpeedOverridesRuleWithoutMutatingIt() {
        // 规则默认参考速度 150 / 峰值 120：同样速度 150 视作「达标以上」，应推高难度
        rule.setWeightNormalizedSpeed(1.0);
        when(modelConfigService.resolve(7, GameMode.ENDLESS_ADAPT))
                .thenReturn(snapshot(null, null, null, null, null, null, null));

        GameAdjustParam baseline = service.calculate(7, GameMode.ENDLESS_ADAPT, 1, 0.85, 150.0, 0, 0.50);
        assertTrue(baseline.getCurrentDifficulty().doubleValue() > 0.50);
        assertEquals(150.0, rule.getMaxReferenceSpeed());

        // 平台把参考速度提到 300、峰值提到 300：速度 150 变成「只有一半」，应压低难度
        ModelConfigSnapshot overridden = snapshot(null, null, null, null, null, null, null);
        overridden.setMaxReferenceSpeed(BigDecimal.valueOf(300));
        overridden.setRefPeakSpeed(BigDecimal.valueOf(300));
        when(modelConfigService.resolve(null, GameMode.ENDLESS_ADAPT)).thenReturn(overridden);

        GameAdjustParam adjusted = service.calculate(null, GameMode.ENDLESS_ADAPT, 1, 0.85, 150.0, 0, 0.50);

        assertTrue(adjusted.getCurrentDifficulty().doubleValue() < 0.50);
        // 平台常量只进入本次投影的规则副本，不能回写共享规则
        assertEquals(150.0, rule.getMaxReferenceSpeed());
        assertEquals(120.0, rule.getRefPeakSpeed());
        assertNotEquals(0, baseline.getCurrentDifficulty().compareTo(adjusted.getCurrentDifficulty()));
    }

    private ModelConfigSnapshot snapshot(BigDecimal minSpeed, BigDecimal maxSpeed, Integer minLength,
                                         Integer maxLength, BigDecimal lastDifficulty,
                                         Date lastAdjustTime, BigDecimal initDifficulty) {
        return ModelConfigSnapshot.builder()
                .minSpeed(minSpeed)
                .maxSpeed(maxSpeed)
                .minStrLength(minLength)
                .maxStrLength(maxLength)
                .lastDifficulty(lastDifficulty)
                .lastAdjustTime(lastAdjustTime)
                .initDifficulty(initDifficulty)
                .build();
    }
}
