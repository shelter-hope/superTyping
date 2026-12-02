package com.typinggame.game.domain.game.service.rule;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuleEngineTest {
    @Test
    void logitRegulatorMovesTowardTargetAndStaysInsideBounds() {
        DifficultyRule rule = new DifficultyRule();
        rule.setColdStartStepMultiplier(1.0); // 关闭冷启动探测，单独验证基础步长封顶
        double high = DifficultyEngine.nextDifficulty(rule, 0.30, 1.0, 150.0, 31, 0, 0);
        double low = DifficultyEngine.nextDifficulty(rule, 0.30, 0.2, 10.0, 1, 10, 0);
        // 远离目标时单步被 step 封顶：上调 0.05、下调 0.05
        assertEquals(0.35, high, 0.0001);
        assertEquals(0.25, low, 0.0001);
        assertTrue(low >= rule.getMinDifficulty());
        assertEquals(0.30, DifficultyEngine.nextDifficulty(rule, 0.30, 0.85, 200.0, 31, 10, 0), 0.0001);
        assertEquals(0.30, DifficultyEngine.nextDifficulty(rule, 0.30, null, 0.0, 1, 0, 0), 0.0001);
        // 边界外不越界
        assertEquals(0.95, DifficultyEngine.nextDifficulty(rule, 0.94, 1.0, 0.0, 1, 0, 0), 0.0001);
        assertEquals(0.15, DifficultyEngine.nextDifficulty(rule, 0.16, 0.2, 0.0, 1, 0, 0), 0.0001);
    }

    @Test
    void deadbandAbsorbsNoiseNearTheTarget() {
        DifficultyRule rule = new DifficultyRule();
        // 0.875 距目标 2.5%，落在 3% 死区里，难度不动
        assertEquals(0.30, DifficultyEngine.nextDifficulty(rule, 0.30, 0.875, 50.0, 1, 0, 0), 0.0001);
        // 同样偏离 5%：上调慢、下调快
        double gentlyUp = DifficultyEngine.nextDifficulty(rule, 0.30, 0.90, 50.0, 1, 0, 0);
        double gentlyDown = DifficultyEngine.nextDifficulty(rule, 0.30, 0.80, 50.0, 1, 0, 0);
        assertTrue(gentlyUp > 0.30 && gentlyUp < 0.335);
        assertTrue(gentlyDown < 0.30 && gentlyDown > 0.265);
        assertTrue(0.30 - gentlyDown > gentlyUp - 0.30);
    }

    @Test
    void lowKeystrokeRoundsScaleDownTheStepToSuppressNoise() {
        DifficultyRule rule = new DifficultyRule();
        // n=20 达到样本基准：全量移动；n=0 未知样本量：不缩放
        double full = DifficultyEngine.nextDifficulty(rule, 0.30, 0.90, 50.0, 1, 0, 20);
        double unknown = DifficultyEngine.nextDifficulty(rule, 0.30, 0.90, 50.0, 1, 0, 0);
        assertEquals(full, unknown, 0.0001);
        // n=10 只有一半样本：移动减半，抑制小样本准确率噪声
        double half = DifficultyEngine.nextDifficulty(rule, 0.30, 0.90, 50.0, 1, 0, 10);
        assertEquals(0.30 + 0.5 * (full - 0.30), half, 0.0001);
    }

    @Test
    void coldStartProbesWithALargerStepUntilDifficultyLeavesTheInitialValue() {
        DifficultyRule rule = new DifficultyRule();
        // 冷启动：难度还停在初始 0.30，单步上限放大到 0.10，一次能走超过 0.05
        double cold = DifficultyEngine.nextDifficulty(rule, 0.30, 0.97, 50.0, 1, 0, 20);
        assertTrue(cold - 0.30 > 0.05);
        // 已经离开初始值后恢复正常步长，最多走 0.05
        double warm = DifficultyEngine.nextDifficulty(rule, 0.35, 0.97, 50.0, 1, 0, 20);
        assertTrue(warm - 0.35 <= 0.05 + 0.0001);
    }

    @Test
    void crossGameDifficultyDecaysWithDaysSinceLastGame() {
        DifficultyRule rule = new DifficultyRule(); // timeDecayPerDay=0.05、timeDecayFloor=0.8
        // 无时间差不衰减
        assertEquals(0.90, DifficultyEngine.timeDecayedDifficulty(rule, 0.90, 0), 0.0001);
        // 4 天衰减 20%，回到 0.90 * 0.8
        assertEquals(0.72, DifficultyEngine.timeDecayedDifficulty(rule, 0.90, 4), 0.0001);
        // 超过下限后不再继续衰减，最多回退到 0.8 比例
        assertEquals(0.72, DifficultyEngine.timeDecayedDifficulty(rule, 0.90, 30), 0.0001);
        // 纯衰减函数不负责夹紧下界，越界由 nextDifficulty 的 clamp 兜底
        assertEquals(0.15 * 0.8, DifficultyEngine.timeDecayedDifficulty(rule, 0.15, 30), 0.0001);
    }

    @Test
    void thetaAndTargetDifficultyFollowTheLogisticModel() {
        DifficultyRule rule = new DifficultyRule();
        double theta = DifficultyEngine.thetaAccuracy(rule, 0.30);
        assertEquals(0.85, DifficultyEngine.predictedAccuracy(rule, theta, 0.30), 0.001);
        double target = DifficultyEngine.targetDifficulty(rule, 0.30, 0.90);
        assertTrue(target > 0.30);
        assertEquals(0.85, DifficultyEngine.predictedAccuracy(rule, DifficultyEngine.thetaAccuracy(rule, target), target), 0.001);
    }

    @Test
    void percentAccuracyIsNormalizedBeforeTheStep() {
        DifficultyRule rule = new DifficultyRule();
        double fromPercent = DifficultyEngine.nextDifficulty(rule, 0.30, 100.0, 0.0, 1, 0, 0);
        double fromRatio = DifficultyEngine.nextDifficulty(rule, 0.30, 1.0, 0.0, 1, 0, 0);
        assertEquals(fromRatio, fromPercent, 0.0001);
    }

    @Test
    void geneticCrossoverAndMutationAreStableForASeed() {
        Random random = new Random(7);
        String child = GeneticEngine.crossover("abcd", "wxyz", 4, random);
        GeneticEngine.Mutation mutation = GeneticEngine.mutate(child, List.of("q"), 1.0, true, new Random(7));
        assertEquals(4, child.length());
        assertTrue(mutation.text().contains("q"));
        List<String> evolved = GeneticEngine.evolve(List.of("abcd", "wxyz"), List.of("q"), 3, 4, 0.0, new Random(7));
        List<String> again = GeneticEngine.evolve(List.of("abcd", "wxyz"), List.of("q"), 3, 4, 0.0, new Random(7));
        assertEquals(again, evolved);
    }

    @Test
    void rejectsWeightsThatDoNotSumToOne() {
        DifficultyRule rule = new DifficultyRule();
        rule.setWeightAccuracy(0.9);
        assertThrows(IllegalArgumentException.class, () -> RuleValidator.validateDifficulty(rule));
    }

    @Test
    void rejectsInvalidTriggerThresholdOrder() {
        DifficultyRule rule = new DifficultyRule();
        rule.setHighAccuracyAdvanceThreshold(40);
        rule.setLowAccuracyRollbackThreshold(80);
        assertThrows(IllegalArgumentException.class, () -> RuleValidator.validateDifficulty(rule));
    }

    @Test
    void acceptsFullDefaultDifficultyRule() {
        RuleValidator.validateDifficulty(new DifficultyRule());
    }

    @Test
    void rejectsParametersThatWouldFreezeOrSkipTheDeadband() {
        DifficultyRule frozen = new DifficultyRule();
        frozen.setLambdaUp(0.0);
        assertThrows(IllegalArgumentException.class, () -> RuleValidator.validateDifficulty(frozen));

        DifficultyRule bigStep = new DifficultyRule();
        bigStep.setStep(0.3);
        assertThrows(IllegalArgumentException.class, () -> RuleValidator.validateDifficulty(bigStep));

        DifficultyRule wideDeadband = new DifficultyRule();
        wideDeadband.setDeadband(0.15);
        assertThrows(IllegalArgumentException.class, () -> RuleValidator.validateDifficulty(wideDeadband));
    }

    @Test
    void defaultMapsTrackAccuracyAndCoverTheOutputRange() {
        DifficultyRule rule = new DifficultyRule();
        assertEquals(3, DifficultyEngine.monsterCount(rule, 0.15, 31));
        assertEquals(6, DifficultyEngine.monsterCount(rule, 0.30, 1));
        assertEquals(25, DifficultyEngine.monsterCount(rule, 0.95, 31));
        DifficultyEngine.Outcome easy = DifficultyEngine.outcome(rule, 0.15, 0.8, 3.0, 1, 15);
        DifficultyEngine.Outcome hard = DifficultyEngine.outcome(rule, 0.95, 0.8, 3.0, 1, 15);
        assertEquals(0.8, easy.speed(), 0.0001);
        assertEquals(1, easy.length());
        assertEquals(3.0, hard.speed(), 0.0001);
        assertEquals(15, hard.length());
        assertEquals(100, hard.normalRatio() + hard.attackRatio() + hard.evasiveRatio() + hard.smartRatio());
        assertEquals(1.0, DifficultyEngine.weakExposureMultiplier(rule, 0), 0.0001);
        assertEquals(1.5, DifficultyEngine.weakExposureMultiplier(rule, 5), 0.0001);
        assertEquals(2.0, DifficultyEngine.weakExposureMultiplier(rule, 10), 0.0001);
        assertEquals(0, DifficultyEngine.pickIndex(new double[]{2, 1}, 0.66));
        assertEquals(1, DifficultyEngine.pickIndex(new double[]{2, 1}, 0.67));
        assertEquals(2, DifficultyEngine.exposureWeight("alpha", java.util.List.of("a"), 1, 2.0));
        assertEquals(1, DifficultyEngine.exposureWeight("xyz", java.util.List.of("a"), 1, 2.0));
    }

    @Test
    void speedWeightIsCenteredOnTheReferenceSpeed() {
        DifficultyRule rule = new DifficultyRule();
        rule.setWeightAccuracy(0.0);
        rule.setWeightNormalizedSpeed(1.0);
        double atReference = DifficultyEngine.nextDifficulty(rule, 0.30, 0.20, 120.0, 1, 0, 0);
        double faster = DifficultyEngine.nextDifficulty(rule, 0.30, 0.20, 150.0, 1, 0, 0);
        // 权重全给速度时，准确率项为 0；速度按 speedErrorScale 折算后推动难度
        assertEquals(0.30, atReference, 0.0001);
        assertEquals(0.30 + 0.25 * (2.0 * 0.2) / 6.0, faster, 0.0001);
    }

    @Test
    void monsterCountRespectsConfiguredBounds() {
        DifficultyRule rule = new DifficultyRule();
        rule.setCountMin(5);
        rule.setCountMax(8);
        rule.setCountBase(100);
        assertEquals(8, DifficultyEngine.monsterCount(rule, 1.0, 50));
    }

    @Test
    void rejectsMutationRateOutsideUnitInterval() {
        GeneticRule rule = new GeneticRule();
        rule.setInRoundMutationRate(1.5);
        assertThrows(IllegalArgumentException.class, () -> RuleValidator.validateGenetic(rule));
    }

    @Test
    void simulateRaisesDifficultyForStrongPlayerAndLowersForWeakPlayer() {
        DifficultyRule rule = new DifficultyRule();
        List<DifficultyEngine.SimulationPoint> strong = DifficultyEngine.simulate(rule,
                List.of(0.96, 0.95, 0.94, 0.95, 0.96, 0.95), List.of(180.0), 6);
        List<DifficultyEngine.SimulationPoint> weak = DifficultyEngine.simulate(rule,
                List.of(0.55, 0.60, 0.58, 0.62, 0.60, 0.61), List.of(50.0), 6);

        assertEquals(6, strong.size());
        assertTrue(strong.get(5).difficulty() > strong.get(0).difficulty());
        assertTrue(weak.get(5).difficulty() < weak.get(0).difficulty());
        assertTrue(strong.get(5).difficulty() > weak.get(5).difficulty());
        assertTrue(weak.get(5).difficulty() >= rule.getMinDifficulty());
        assertTrue(strong.get(5).difficulty() <= rule.getMaxDifficulty());
        DifficultyEngine.SimulationPoint first = strong.get(0);
        assertTrue(first.monsterCount() >= rule.getCountMin() && first.monsterCount() <= rule.getCountMax());
        assertEquals(100, first.normalRatio() + first.attackRatio()
                + first.evasiveRatio() + first.smartRatio());
    }

    @Test
    void simulateKeepsDifficultyFlatWhenAccuracyMatchesTarget() {
        DifficultyRule rule = new DifficultyRule();
        for (DifficultyEngine.SimulationPoint point : DifficultyEngine.simulate(rule,
                List.of(rule.getTargetAccuracy()), List.of(0.0), 8)) {
            assertEquals(rule.getInitialDifficulty(), point.difficulty(), 0.0001);
        }
    }
}
