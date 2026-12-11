package com.typinggame.game.domain.model.service.impl;

import com.typinggame.dto.game.GameAdjustParam;
import com.typinggame.enums.GameMode;
import com.typinggame.game.domain.game.service.rule.DifficultyEngine;
import com.typinggame.game.domain.game.service.rule.DifficultyRule;
import com.typinggame.game.domain.game.service.rule.RuleConfigProvider;
import com.typinggame.game.domain.model.service.DifficultyModelService;
import com.typinggame.game.domain.model.service.ModelConfigService;
import com.typinggame.game.domain.model.service.ModelConfigSnapshot;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Date;

/**
 * 领域服务实现：承接 Controller/用例编排。
 */
@Service
public class DifficultyModelServiceImpl implements DifficultyModelService {

    private static final BigDecimal DEFAULT_MIN_SPEED = BigDecimal.valueOf(0.8);
    private static final BigDecimal DEFAULT_MAX_SPEED = BigDecimal.valueOf(3.0);

    private final ModelConfigService modelConfigService;
    private final RuleConfigProvider ruleConfigProvider;

    public DifficultyModelServiceImpl(ModelConfigService modelConfigService,
                                      RuleConfigProvider ruleConfigProvider) {
        this.modelConfigService = modelConfigService;
        this.ruleConfigProvider = ruleConfigProvider;
    }

    @Override
    public GameAdjustParam calculate(Integer userId, GameMode gameMode, int roundNum, Double recentAccuracy, Double recentSpeed, int weakCharCount) {
        return calculate(userId, gameMode, roundNum, recentAccuracy, recentSpeed, weakCharCount, null);
    }

    @Override
    public GameAdjustParam calculate(Integer userId, GameMode gameMode, int roundNum, Double recentAccuracy, Double recentSpeed, int weakCharCount, Double previousDifficulty) {
        DifficultyRule rule = copyRule(ruleConfigProvider.difficultyFor(userId));
        ModelConfigSnapshot config = modelConfigService.resolve(userId, gameMode);
        applyPlatformConstants(rule, config);

        double previous = previousDifficulty != null
                ? previousDifficulty
                : storedDifficulty(config, rule);
        double difficulty = DifficultyEngine.nextDifficulty(rule, previous, recentAccuracy, recentSpeed, roundNum, weakCharCount, 0);
        return present(rule, difficulty, roundNum, config);
    }

    @Override
    public GameAdjustParam project(Integer userId, GameMode gameMode, int roundNum, Double difficulty) {
        DifficultyRule rule = copyRule(ruleConfigProvider.difficultyFor(userId));
        ModelConfigSnapshot config = modelConfigService.resolve(userId, gameMode);
        applyPlatformConstants(rule, config);
        double resolved = difficulty != null ? difficulty : storedDifficulty(config, rule);
        return present(rule, resolved, roundNum, config);
    }

    /** 平台模型常量优先于规则默认值，保持与历史读取顺序一致。 */
    private void applyPlatformConstants(DifficultyRule rule, ModelConfigSnapshot config) {
        if (config.getMaxReferenceSpeed() != null) rule.setMaxReferenceSpeed(config.getMaxReferenceSpeed().doubleValue());
        if (config.getRefPeakSpeed() != null) rule.setRefPeakSpeed(config.getRefPeakSpeed().doubleValue());
    }

    private GameAdjustParam present(DifficultyRule rule, double difficulty, int roundNum, ModelConfigSnapshot config) {
        BigDecimal minSpeed = config.getMinSpeed() != null ? config.getMinSpeed() : DEFAULT_MIN_SPEED;
        BigDecimal maxMonsterSpeed = config.getMaxSpeed() != null ? config.getMaxSpeed() : DEFAULT_MAX_SPEED;
        int minLength = config.getMinStrLength() != null ? config.getMinStrLength() : 1;
        int maxLength = config.getMaxStrLength() != null ? config.getMaxStrLength() : 15;
        DifficultyEngine.Outcome outcome = DifficultyEngine.outcome(rule, difficulty, minSpeed.doubleValue(), maxMonsterSpeed.doubleValue(), minLength, maxLength);

        GameAdjustParam param = new GameAdjustParam();
        param.setCurrentDifficulty(scale(outcome.difficulty()));
        param.setMonsterSpeed(scale(outcome.speed()));
        param.setMonsterCount(DifficultyEngine.monsterCount(rule, outcome.difficulty(), roundNum));
        param.setAvgStringLength(outcome.length());
        param.setNormalRatio(outcome.normalRatio());
        param.setAttackRatio(outcome.attackRatio());
        param.setEvasiveRatio(outcome.evasiveRatio());
        param.setSmartRatio(outcome.smartRatio());
        return param;
    }

    private DifficultyRule copyRule(DifficultyRule source) {
        DifficultyRule copy = new DifficultyRule();
        copy.setWeightAccuracy(source.getWeightAccuracy());
        copy.setWeightNormalizedSpeed(source.getWeightNormalizedSpeed());
        copy.setWeightHistorySpeed(source.getWeightHistorySpeed());
        copy.setWeightComposure(source.getWeightComposure());
        copy.setWeakExposureGain(source.getWeakExposureGain());
        copy.setWeightRound(source.getWeightRound());
        copy.setTargetAccuracy(source.getTargetAccuracy());
        copy.setGain(source.getGain());
        copy.setLogitSlope(source.getLogitSlope());
        copy.setDeadband(source.getDeadband());
        copy.setKeystrokeReference(source.getKeystrokeReference());
        copy.setColdStartStepMultiplier(source.getColdStartStepMultiplier());
        copy.setTimeDecayPerDay(source.getTimeDecayPerDay());
        copy.setTimeDecayFloor(source.getTimeDecayFloor());
        copy.setLambdaUp(source.getLambdaUp());
        copy.setLambdaDown(source.getLambdaDown());
        copy.setSpeedErrorScale(source.getSpeedErrorScale());
        copy.setStep(source.getStep());
        copy.setMinDifficulty(source.getMinDifficulty());
        copy.setMaxDifficulty(source.getMaxDifficulty());
        copy.setInitialDifficulty(source.getInitialDifficulty());
        copy.setMaxReferenceSpeed(source.getMaxReferenceSpeed());
        copy.setRefPeakSpeed(source.getRefPeakSpeed());
        copy.setWeakCharDivisor(source.getWeakCharDivisor());
        copy.setSpeedSpan(source.getSpeedSpan());
        copy.setCountBase(source.getCountBase());
        copy.setCountRoundFactor(source.getCountRoundFactor());
        copy.setCountDifficultyFactor(source.getCountDifficultyFactor());
        copy.setCountMin(source.getCountMin());
        copy.setCountMax(source.getCountMax());
        copy.setNormalBase(source.getNormalBase());
        copy.setNormalSlope(source.getNormalSlope());
        copy.setNormalMin(source.getNormalMin());
        copy.setNormalMax(source.getNormalMax());
        copy.setAttackBase(source.getAttackBase());
        copy.setAttackSlope(source.getAttackSlope());
        copy.setAttackMin(source.getAttackMin());
        copy.setAttackMax(source.getAttackMax());
        copy.setEvasiveBase(source.getEvasiveBase());
        copy.setEvasiveSlope(source.getEvasiveSlope());
        copy.setEvasiveMin(source.getEvasiveMin());
        copy.setEvasiveMax(source.getEvasiveMax());
        copy.setRoundLogBase(source.getRoundLogBase());
        copy.setHighAccuracyAdvanceThreshold(source.getHighAccuracyAdvanceThreshold());
        copy.setLowAccuracyRollbackThreshold(source.getLowAccuracyRollbackThreshold());
        return copy;
    }

    /**
     * 冷启动用模式初始难度，有历史时用用户上一轮难度并按距上次对局天数衰减。
     */
    private double storedDifficulty(ModelConfigSnapshot config, DifficultyRule rule) {
        BigDecimal base = config.getLastDifficulty() != null ? config.getLastDifficulty() : config.getInitDifficulty();
        double difficulty = weight(base, rule.getInitialDifficulty());
        if (config.getLastDifficulty() != null && config.getLastAdjustTime() != null) {
            difficulty = DifficultyEngine.timeDecayedDifficulty(rule, difficulty, daysSince(config.getLastAdjustTime()));
        }
        return difficulty;
    }

    private static double daysSince(Date lastAdjustTime) {
        long elapsedMillis = Math.max(0, System.currentTimeMillis() - lastAdjustTime.getTime());
        return elapsedMillis / 86_400_000.0;
    }

    private double weight(BigDecimal value, double fallback) {
        return value == null ? fallback : value.doubleValue();
    }

    private BigDecimal scale(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }
}
