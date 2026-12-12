package com.typinggame.game.domain.game.service.rule;

import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 规则校验入口：默认配置必须合法，任何越界字段都应在保存前被拒绝，避免脏规则进入生效链路。
 */
class RuleValidatorTest {

    @Test
    void defaultRulesPassValidation() {
        assertDoesNotThrow(() -> RuleValidator.validateDifficulty(new DifficultyRule()));
        assertDoesNotThrow(() -> RuleValidator.validateGenetic(new GeneticRule()));
    }

    @Test
    void nullRulesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> RuleValidator.validateDifficulty(null));
        assertThrows(IllegalArgumentException.class, () -> RuleValidator.validateGenetic(null));
    }

    @Test
    void invalidDifficultyFieldsAreRejected() {
        assertInvalid(rule -> rule.setWeightAccuracy(0.5));
        assertInvalid(rule -> rule.setWeightComposure(1.5));
        assertInvalid(rule -> rule.setWeakExposureGain(-0.1));
        assertInvalid(rule -> rule.setWeightRound(1.5));
        assertInvalid(rule -> rule.setTargetAccuracy(1.1));
        assertInvalid(rule -> rule.setGain(3));
        assertInvalid(rule -> rule.setStep(0));
        assertInvalid(rule -> rule.setStep(0.3));
        assertInvalid(rule -> rule.setLogitSlope(0.5));
        assertInvalid(rule -> rule.setDeadband(0.5));
        assertInvalid(rule -> rule.setKeystrokeReference(0));
        assertInvalid(rule -> rule.setColdStartStepMultiplier(0.5));
        assertInvalid(rule -> rule.setTimeDecayPerDay(2));
        assertInvalid(rule -> rule.setTimeDecayFloor(-1));
        assertInvalid(rule -> rule.setLambdaUp(0));
        assertInvalid(rule -> rule.setLambdaDown(2));
        assertInvalid(rule -> rule.setSpeedErrorScale(11));
        assertInvalid(rule -> rule.setMinDifficulty(-0.1));
        assertInvalid(rule -> rule.setMaxDifficulty(1.1));
        assertInvalid(rule -> {
            rule.setMinDifficulty(0.5);
            rule.setMaxDifficulty(0.5);
        });
        assertInvalid(rule -> rule.setInitialDifficulty(0.1));
        assertInvalid(rule -> rule.setCountMin(0));
        assertInvalid(rule -> rule.setCountMax(2));
        assertInvalid(rule -> rule.setMaxReferenceSpeed(0));
        assertInvalid(rule -> rule.setRefPeakSpeed(0));
        assertInvalid(rule -> rule.setWeakCharDivisor(0));
        assertInvalid(rule -> rule.setSpeedSpan(0));
        assertInvalid(rule -> rule.setRoundLogBase(0));
        assertInvalid(rule -> rule.setNormalMin(-1));
        assertInvalid(rule -> rule.setNormalMax(200));
        assertInvalid(rule -> {
            rule.setNormalMin(90);
            rule.setNormalMax(80);
        });
        assertInvalid(rule -> rule.setAttackMin(-1));
        assertInvalid(rule -> {
            rule.setAttackMin(60);
            rule.setAttackMax(50);
        });
        assertInvalid(rule -> rule.setEvasiveMax(200));
        assertInvalid(rule -> rule.setHighAccuracyAdvanceThreshold(101));
        assertInvalid(rule -> rule.setLowAccuracyRollbackThreshold(-1));
        assertInvalid(rule -> rule.setLowAccuracyRollbackThreshold(85));
    }

    @Test
    void invalidGeneticFieldsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> {
            GeneticRule rule = new GeneticRule();
            rule.setInRoundParentLimit(0);
            RuleValidator.validateGenetic(rule);
        });
        assertThrows(IllegalArgumentException.class, () -> {
            GeneticRule rule = new GeneticRule();
            rule.setInRoundMutationRate(1.5);
            RuleValidator.validateGenetic(rule);
        });
        assertThrows(IllegalArgumentException.class, () -> {
            GeneticRule rule = new GeneticRule();
            rule.setCrossRoundMutationRate(-0.1);
            RuleValidator.validateGenetic(rule);
        });
        assertThrows(IllegalArgumentException.class, () -> {
            GeneticRule rule = new GeneticRule();
            rule.setEliteRatio(0.6);
            RuleValidator.validateGenetic(rule);
        });
        assertThrows(IllegalArgumentException.class, () -> {
            GeneticRule rule = new GeneticRule();
            rule.setTournamentSize(0);
            RuleValidator.validateGenetic(rule);
        });
        assertThrows(IllegalArgumentException.class, () -> {
            GeneticRule rule = new GeneticRule();
            rule.setCrossover(" ");
            RuleValidator.validateGenetic(rule);
        });
        assertThrows(IllegalArgumentException.class, () -> {
            GeneticRule rule = new GeneticRule();
            rule.setCrossover("BAD");
            RuleValidator.validateGenetic(rule);
        });
        assertDoesNotThrow(() -> {
            GeneticRule rule = new GeneticRule();
            rule.setCrossover(" single_point ");
            RuleValidator.validateGenetic(rule);
        });
    }

    private static void assertInvalid(Consumer<DifficultyRule> mutation) {
        DifficultyRule rule = new DifficultyRule();
        mutation.accept(rule);
        assertThrows(IllegalArgumentException.class, () -> RuleValidator.validateDifficulty(rule));
    }
}
