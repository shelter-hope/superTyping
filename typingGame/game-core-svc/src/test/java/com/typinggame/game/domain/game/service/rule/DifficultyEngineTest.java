package com.typinggame.game.domain.game.service.rule;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 难度引擎边界：缺失观测、死区、冷启动缩放、时间衰减、占比溢出与仿真序列兜底。
 */
class DifficultyEngineTest {

    private final DifficultyRule rule = new DifficultyRule();

    @Test
    void missingAccuracyAndDeadbandKeepPreviousDifficulty() {
        assertEquals(0.4, DifficultyEngine.nextDifficulty(rule, 0.4, null, null, 1, 0, 20));
        // 0.86 与目标 0.85 的偏差落在 0.03 死区内，不应移动难度
        assertEquals(0.4, DifficultyEngine.nextDifficulty(rule, 0.4, 0.86, 0.0, 1, 0, 20));
        // 超出区间时先夹紧到规则上下界再返回
        assertEquals(rule.getMaxDifficulty(),
                DifficultyEngine.nextDifficulty(rule, 1.2, null, null, 1, 0, 0), 1e-9);
    }

    @Test
    void lowAccuracyMovesDownAndHighAccuracyMovesUp() {
        double down = DifficultyEngine.nextDifficulty(rule, 0.5, 0.3, null, 5, 0, 50);
        double up = DifficultyEngine.nextDifficulty(rule, 0.5, 0.98, null, 5, 0, 50);

        assertTrue(down < 0.5);
        assertTrue(up > 0.5);
        // 单轮移动受 step 上限约束，两个方向的位移都应等于步长上限
        assertEquals(rule.getStep(), 0.5 - down, 1e-9);
        assertEquals(rule.getStep(), up - 0.5, 1e-9);
    }

    @Test
    void smallSampleAndColdStartScaleTheStep() {
        DifficultyRule warm = new DifficultyRule();
        warm.setInitialDifficulty(0.5);
        double cold = DifficultyEngine.nextDifficulty(rule, 0.30, 0.3, null, 1, 0, 40);
        double warmMove = DifficultyEngine.nextDifficulty(warm, 0.30, 0.3, null, 1, 0, 40);
        double tiny = DifficultyEngine.nextDifficulty(warm, 0.30, 0.3, null, 1, 0, 1);

        assertTrue(0.30 - cold > 0.30 - warmMove);
        assertTrue(0.30 - tiny < 0.30 - warmMove);
    }

    @Test
    void thetaAndTargetDifficultyDescribeTheSameModel() {
        double theta = DifficultyEngine.thetaAccuracy(rule, 0.5);
        assertTrue(theta > 0.5);
        assertEquals(rule.getTargetAccuracy(),
                DifficultyEngine.predictedAccuracy(rule, theta, 0.5), 1e-2);
        assertEquals(0.5, DifficultyEngine.targetDifficulty(rule, 0.5, null), 1e-9);
        assertTrue(DifficultyEngine.targetDifficulty(rule, 0.5, 0.3) < 0.5);
    }

    @Test
    void timeDecayStopsAtFloor() {
        assertEquals(0.5, DifficultyEngine.timeDecayedDifficulty(rule, 0.5, 0), 1e-9);
        assertEquals(0.5 * rule.getTimeDecayFloor(),
                DifficultyEngine.timeDecayedDifficulty(rule, 0.5, 100), 1e-9);
    }

    @Test
    void outcomeRedistributesWhenProportionsOverflow() {
        DifficultyRule crowded = new DifficultyRule();
        crowded.setNormalBase(100);
        crowded.setNormalMax(100);
        crowded.setAttackBase(100);
        crowded.setAttackMax(100);
        crowded.setEvasiveBase(100);
        crowded.setEvasiveMax(100);

        DifficultyEngine.Outcome outcome = DifficultyEngine.outcome(crowded, 0.95, 1, 3, 1, 15);

        assertEquals(100, outcome.normalRatio() + outcome.attackRatio() + outcome.evasiveRatio() + outcome.smartRatio());
        assertTrue(outcome.smartRatio() >= 0);
    }

    @Test
    void monsterCountAndRatiosRespectConfiguredBounds() {
        DifficultyRule fixed = new DifficultyRule();
        fixed.setCountMin(7);
        fixed.setCountMax(7);
        assertEquals(7, DifficultyEngine.monsterCount(fixed, 0.5, 3));

        DifficultyRule flat = new DifficultyRule();
        flat.setMinDifficulty(0.5);
        flat.setMaxDifficulty(0.5);
        DifficultyEngine.Outcome flatOutcome = DifficultyEngine.outcome(flat, 0.5, 1, 3, 1, 15);
        assertEquals(0.5, flatOutcome.difficulty());
        assertEquals(1.0, flatOutcome.speed(), 1e-9);

        DifficultyRule spanning = new DifficultyRule();
        spanning.setSpeedSpan(2.0);
        assertEquals(3.0, DifficultyEngine.outcome(spanning, 0.95, 1, 3, 1, 15).speed(), 1e-9);
    }

    @Test
    void weakExposureAndWeightedPickHandleEmptyInputs() {
        assertEquals(1.0, DifficultyEngine.weakExposureMultiplier(rule, -3), 1e-9);
        assertEquals(2.0, DifficultyEngine.weakExposureMultiplier(rule, 100), 1e-9);

        assertEquals(5, DifficultyEngine.exposureWeight("abc", List.of("a"), 5, 1.0));
        assertEquals(5, DifficultyEngine.exposureWeight(null, List.of("a"), 5, 2.0));
        assertEquals(10, DifficultyEngine.exposureWeight("abc", List.of("a"), 5, 2.0));
        assertEquals(5, DifficultyEngine.exposureWeight("abc", List.of("z"), 5, 2.0));

        assertEquals("", DifficultyEngine.pickWeighted(null, null, 1, new Random(1)));
        assertEquals("", DifficultyEngine.pickWeighted(List.of(), null, 1, new Random(1)));
        assertEquals("b", DifficultyEngine.pickWeighted(List.of("a", "b"), null, 1, new Random(1)));
        assertEquals(0, DifficultyEngine.pickIndex(new double[]{0, 0}, 0.5));
        assertEquals(1, DifficultyEngine.pickIndex(new double[]{1, 1}, 1.0));
    }

    @Test
    void simulateFallsBackOnShortOrNullSeriesAndCapsRounds() {
        List<DifficultyEngine.SimulationPoint> single =
                DifficultyEngine.simulate(rule, List.of(0.5), null, 0);

        assertEquals(1, single.size());
        assertEquals(0.5, single.get(0).accuracy(), 1e-9);
        assertEquals(rule.getTargetAccuracy(),
                DifficultyEngine.simulate(rule, null, null, 1).get(0).accuracy(), 1e-9);
        // 序列中的 null 项回退到目标准确率
        assertEquals(rule.getTargetAccuracy(),
                DifficultyEngine.simulate(rule, Arrays.asList(0.5, null), null, 2).get(1).accuracy(), 1e-9);
        assertEquals(200, DifficultyEngine.simulate(rule, new ArrayList<>(), null, 10_000).size());
    }

    @Test
    void logitAndLogisticStayFiniteAtExtremes() {
        assertTrue(Double.isFinite(DifficultyEngine.logit(0)));
        assertTrue(Double.isFinite(DifficultyEngine.logit(1)));
        assertFalse(Double.isNaN(DifficultyEngine.logistic(50)));
        assertEquals(0.0, DifficultyEngine.clamp(-1, 0, 1));
        assertEquals(1.0, DifficultyEngine.normalizeAccuracy(150.0, 0.85));
    }

    @Test
    void roundProgressClampsToOne() {
        assertTrue(DifficultyEngine.roundProgress(rule, 1) > 0);
        assertEquals(1.0, DifficultyEngine.roundProgress(rule, 10_000), 1e-9);
    }
}
