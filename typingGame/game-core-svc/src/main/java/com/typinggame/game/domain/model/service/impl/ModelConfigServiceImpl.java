package com.typinggame.game.domain.model.service.impl;

import com.typinggame.enums.GameMode;
import com.typinggame.game.domain.game.entity.SystemMonsterCommoConfig;
import com.typinggame.game.domain.game.service.MonsterCommoConfigService;
import com.typinggame.game.domain.model.entity.ModelConstant;
import com.typinggame.game.domain.model.entity.ModelInitParams;
import com.typinggame.game.domain.model.entity.UserModelParams;
import com.typinggame.game.domain.model.repository.ModelConstantRepository;
import com.typinggame.game.domain.model.repository.ModelInitParamsRepository;
import com.typinggame.game.domain.model.repository.UserModelParamsRepository;
import com.typinggame.game.domain.model.service.ModelConfigService;
import com.typinggame.game.domain.model.service.ModelConfigSnapshot;
import com.typinggame.game.support.config.ConfigLayer;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 模型配置统一读取实现：一次解析平台常量、模式参数与用户参数，缺失字段逐级回落。
 *
 * <p>关键约束：模式行不存在时才使用 {@link ModelInitParams} 的字段默认值；
 * 模式行存在但字段为 NULL 时保持 NULL，交由调用方按规则默认值处理，避免悄悄改变历史行为。
 */
@Service
public class ModelConfigServiceImpl implements ModelConfigService {

    private static final BigDecimal DEFAULT_MAX_ADJUST_RATIO = BigDecimal.valueOf(0.30);
    private static final BigDecimal DEFAULT_SMOOTH_ADJUST_COEFF = BigDecimal.valueOf(0.80);
    private static final BigDecimal DEFAULT_WEIGHT_REAL_ACCURACY = BigDecimal.valueOf(0.35);
    private static final BigDecimal DEFAULT_WEIGHT_REAL_SPEED = BigDecimal.valueOf(0.25);
    private static final BigDecimal DEFAULT_WEIGHT_CHAR_ERROR_RATE = BigDecimal.valueOf(0.20);
    private static final BigDecimal DEFAULT_WEIGHT_HISTORY_ACCURACY = BigDecimal.valueOf(0.10);
    private static final BigDecimal DEFAULT_WEIGHT_HISTORY_PEAK_SPEED = BigDecimal.valueOf(0.05);
    private static final BigDecimal DEFAULT_WEIGHT_ERROR_CHAR_RATIO = BigDecimal.valueOf(0.05);
    private static final BigDecimal DEFAULT_WEIGHT_CURRENT_ROUND = BigDecimal.valueOf(0.10);

    private final ModelInitParamsRepository modelInitParamsRepository;
    private final ModelConstantRepository modelConstantRepository;
    private final UserModelParamsRepository userModelParamsRepository;
    private final MonsterCommoConfigService monsterCommoConfigService;

    public ModelConfigServiceImpl(ModelInitParamsRepository modelInitParamsRepository,
                                  ModelConstantRepository modelConstantRepository,
                                  UserModelParamsRepository userModelParamsRepository,
                                  MonsterCommoConfigService monsterCommoConfigService) {
        this.modelInitParamsRepository = modelInitParamsRepository;
        this.modelConstantRepository = modelConstantRepository;
        this.userModelParamsRepository = userModelParamsRepository;
        this.monsterCommoConfigService = monsterCommoConfigService;
    }

    @Override
    public ModelConfigSnapshot resolve(Integer userId, GameMode gameMode) {
        ModelInitParams modeParams = modelInitParamsRepository.findByGameMode(gameMode.name()).stream()
                .findFirst()
                .orElse(null);
        boolean modeRowPresent = modeParams != null;
        if (!modeRowPresent) {
            modeParams = new ModelInitParams();
        }
        UserModelParams userParams = userId == null ? null
                : userModelParamsRepository.findByUserIdAndGameMode(userId, gameMode.name()).orElse(null);
        ModelConstant constants = modelConstantRepository.findAll().stream().findFirst().orElse(null);
        SystemMonsterCommoConfig bounds = monsterCommoConfigService.getBounds();
        Map<String, String> sources = new LinkedHashMap<>();

        ModelConfigSnapshot snapshot = ModelConfigSnapshot.builder()
                .initDifficulty(modeParams.getInitDifficulty())
                .lastDifficulty(userParams == null ? null : userParams.getLastDifficulty())
                .lastAdjustTime(userParams == null ? null : userParams.getLastAdjustTime())
                .maxAdjustRatio(pick(userParams == null ? null : userParams.getMaxAdjustRatio(),
                        modeParams.getMaxAdjustRatio(), DEFAULT_MAX_ADJUST_RATIO, "maxAdjustRatio", sources))
                .smoothAdjustCoeff(pick(userParams == null ? null : userParams.getSmoothAdjustCoeff(),
                        modeParams.getSmoothAdjustCoeff(), DEFAULT_SMOOTH_ADJUST_COEFF, "smoothAdjustCoeff", sources))
                .consecutiveMismatchRound(pick(userParams == null ? null : userParams.getConsecutiveMismatchRound(),
                        modeParams.getConsecutiveMismatchRound(), 0, "consecutiveMismatchRound", sources))
                .fatigueBufferFlag(pick(userParams == null ? null : userParams.getFatigueBufferFlag(),
                        modeParams.getFatigueBufferFlag(), Boolean.FALSE, "fatigueBufferFlag", sources))
                .progressSpeedFlag(pick(userParams == null ? null : userParams.getProgressSpeedFlag(),
                        modeParams.getProgressSpeedFlag(), Boolean.FALSE, "progressSpeedFlag", sources))
                .rollbackFlag(pick(userParams == null ? null : userParams.getRollbackFlag(),
                        modeParams.getRollbackFlag(), Boolean.FALSE, "rollbackFlag", sources))
                .weightRealAccuracy(pick(userParams == null ? null : userParams.getWeightRealAccuracy(),
                        modeParams.getWeightRealAccuracy(), DEFAULT_WEIGHT_REAL_ACCURACY, "weightRealAccuracy", sources))
                .weightRealSpeed(pick(userParams == null ? null : userParams.getWeightRealSpeed(),
                        modeParams.getWeightRealSpeed(), DEFAULT_WEIGHT_REAL_SPEED, "weightRealSpeed", sources))
                .weightCharErrorRate(pick(userParams == null ? null : userParams.getWeightCharErrorRate(),
                        modeParams.getWeightCharErrorRate(), DEFAULT_WEIGHT_CHAR_ERROR_RATE, "weightCharErrorRate", sources))
                .weightHistoryAccuracy(pick(userParams == null ? null : userParams.getWeightHistoryAccuracy(),
                        modeParams.getWeightHistoryAccuracy(), DEFAULT_WEIGHT_HISTORY_ACCURACY, "weightHistoryAccuracy", sources))
                .weightHistoryPeakSpeed(pick(userParams == null ? null : userParams.getWeightHistoryPeakSpeed(),
                        modeParams.getWeightHistoryPeakSpeed(), DEFAULT_WEIGHT_HISTORY_PEAK_SPEED, "weightHistoryPeakSpeed", sources))
                .weightErrorCharRatio(pick(userParams == null ? null : userParams.getWeightErrorCharRatio(),
                        modeParams.getWeightErrorCharRatio(), DEFAULT_WEIGHT_ERROR_CHAR_RATIO, "weightErrorCharRatio", sources))
                .weightCurrentRound(pick(userParams == null ? null : userParams.getWeightCurrentRound(),
                        modeParams.getWeightCurrentRound(), DEFAULT_WEIGHT_CURRENT_ROUND, "weightCurrentRound", sources))
                .maxReferenceSpeed(constants == null ? null : constants.getMaxSpeed())
                .refPeakSpeed(constants == null ? null : constants.getRefPeakSpeed())
                .minSpeed(bounds == null ? null : bounds.getMinSpeed())
                .maxSpeed(bounds == null ? null : bounds.getMaxSpeed())
                .minStrLength(bounds == null ? null : bounds.getMinStrLength())
                .maxStrLength(bounds == null ? null : bounds.getMaxStrLength())
                .sources(sources)
                .build();
        recordSource("initDifficulty", modeRowPresent && modeParams.getInitDifficulty() != null
                ? ConfigLayer.MODE : ConfigLayer.DEFAULT, sources);
        recordSource("lastDifficulty", snapshot.getLastDifficulty() == null ? ConfigLayer.DEFAULT : ConfigLayer.USER, sources);
        recordSource("lastAdjustTime", snapshot.getLastAdjustTime() == null ? ConfigLayer.DEFAULT : ConfigLayer.USER, sources);
        recordSource("modelConstant", constants == null ? ConfigLayer.DEFAULT : ConfigLayer.PLATFORM, sources);
        recordSource("monsterBounds", bounds == null ? ConfigLayer.DEFAULT : ConfigLayer.PLATFORM, sources);
        // 模式行不存在时，上面的非空值来自 ModelInitParams 字段默认值，来源应标记 DEFAULT 而非 MODE。
        if (!modeRowPresent) {
            sources.replaceAll((field, layer) -> ConfigLayer.MODE.name().equals(layer)
                    ? ConfigLayer.DEFAULT.name() : layer);
        }
        return snapshot;
    }

    /** 按 用户 → 模式 → 默认 顺序取第一个非空值，并记录命中层级。 */
    private <T> T pick(T userValue, T modeValue, T defaultValue, String field, Map<String, String> sources) {
        if (userValue != null) {
            recordSource(field, ConfigLayer.USER, sources);
            return userValue;
        }
        if (modeValue != null) {
            recordSource(field, ConfigLayer.MODE, sources);
            return modeValue;
        }
        recordSource(field, ConfigLayer.DEFAULT, sources);
        return defaultValue;
    }

    private void recordSource(String field, ConfigLayer layer, Map<String, String> sources) {
        sources.put(field, layer.name());
    }
}
