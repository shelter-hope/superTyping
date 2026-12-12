package com.typinggame.game.domain.model.service.impl;

import com.typinggame.game.domain.model.entity.ModelInitParams;
import com.typinggame.game.domain.model.entity.UserModelAdaptLog;
import com.typinggame.game.domain.model.entity.UserModelParams;
import com.typinggame.game.domain.model.repository.ModelInitParamsRepository;
import com.typinggame.game.domain.model.repository.UserModelAdaptLogRepository;
import com.typinggame.game.domain.model.repository.UserModelParamsRepository;
import com.typinggame.game.domain.model.service.UserModelService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * 用户模型参数门面实现：只做参数读取、落库与初始化映射，算法计算仍留在调用方或模型域内。
 */
@Service
public class UserModelServiceImpl implements UserModelService {

    private final UserModelParamsRepository userModelParamsRepository;
    private final ModelInitParamsRepository modelInitParamsRepository;
    private final UserModelAdaptLogRepository userModelAdaptLogRepository;
    private final UserModelParamsCreator userModelParamsCreator;

    public UserModelServiceImpl(UserModelParamsRepository userModelParamsRepository,
                                ModelInitParamsRepository modelInitParamsRepository,
                                UserModelAdaptLogRepository userModelAdaptLogRepository,
                                UserModelParamsCreator userModelParamsCreator) {
        this.userModelParamsRepository = userModelParamsRepository;
        this.modelInitParamsRepository = modelInitParamsRepository;
        this.userModelAdaptLogRepository = userModelAdaptLogRepository;
        this.userModelParamsCreator = userModelParamsCreator;
    }

    @Override
    public Optional<UserModelParams> findUserModelParams(Integer userId, String gameMode) {
        return userModelParamsRepository.findByUserIdAndGameMode(userId, gameMode);
    }

    @Override
    public UserModelParams findOrCreateUserModelParams(Integer userId, String gameMode,
                                                       Supplier<UserModelParams> candidateFactory) {
        return userModelParamsRepository.findByUserIdAndGameMode(userId, gameMode)
                .orElseGet(() -> {
                    try {
                        return userModelParamsCreator.insert(candidateFactory.get());
                    } catch (DataIntegrityViolationException e) {
                        // 并发首次结算/首次登录同时插入时，唯一键只保留一行，回读胜出行继续本次更新
                        return userModelParamsCreator.findByUserIdAndGameMode(userId, gameMode)
                                .orElseThrow(() -> new IllegalStateException(
                                        "用户模型参数并发初始化后回读失败 userId=" + userId
                                                + ", gameMode=" + gameMode, e));
                    }
                });
    }

    @Override
    public UserModelParams saveUserModelParams(UserModelParams params) {
        return userModelParamsRepository.save(params);
    }

    @Override
    public ModelInitParams findInitParams(String gameMode) {
        return modelInitParamsRepository.findByGameMode(gameMode).stream()
                .findFirst().orElseGet(ModelInitParams::new);
    }

    @Override
    public UserModelAdaptLog saveAdaptLog(UserModelAdaptLog log) {
        return userModelAdaptLogRepository.save(log);
    }

    @Override
    public void bootstrapUserModelParams(Integer userId) {
        List<ModelInitParams> systemParams = modelInitParamsRepository.findAll();
        if (systemParams == null || systemParams.isEmpty()) {
            return;
        }
        for (ModelInitParams init : systemParams) {
            // 与结算侧共用同一并发兜底逻辑：并发登录/首次结算同时初始化时只落一行
            findOrCreateUserModelParams(userId, init.getGameMode(), () -> mapToUserModelParams(init, userId));
        }
    }

    private UserModelParams mapToUserModelParams(ModelInitParams init, Integer userId) {
        UserModelParams p = new UserModelParams();
        p.setUserId(userId);
        p.setGameMode(init.getGameMode());
        p.setLatestRound(0);
        p.setLastDifficulty(init.getInitDifficulty());
        p.setWeightRealAccuracy(init.getWeightRealAccuracy());
        p.setWeightRealSpeed(init.getWeightRealSpeed());
        p.setWeightCharErrorRate(init.getWeightCharErrorRate());
        p.setWeightHistoryAccuracy(init.getWeightHistoryAccuracy());
        p.setWeightHistoryPeakSpeed(init.getWeightHistoryPeakSpeed());
        p.setWeightErrorCharRatio(init.getWeightErrorCharRatio());
        p.setWeightCurrentRound(init.getWeightCurrentRound());
        p.setFatigueBufferFlag(init.getFatigueBufferFlag());
        p.setProgressSpeedFlag(init.getProgressSpeedFlag());
        p.setRollbackFlag(init.getRollbackFlag());
        p.setMaxAdjustRatio(init.getMaxAdjustRatio());
        p.setSmoothAdjustCoeff(init.getSmoothAdjustCoeff());
        p.setCrossoverRate(BigDecimal.valueOf(0.8));
        p.setMutationRate(BigDecimal.valueOf(0.1));
        p.setSpeedAdjustCoeff(BigDecimal.ONE);
        p.setLengthAdjustCoeff(BigDecimal.ONE);
        p.setConsecutiveMismatchRound(init.getConsecutiveMismatchRound() != null ? init.getConsecutiveMismatchRound() : 0);
        p.setLastAdjustTime(init.getLastAdjustTime() != null ? Timestamp.valueOf(init.getLastAdjustTime()) : null);
        Date now = new Date();
        p.setCreateTime(now);
        p.setUpdateTime(now);
        return p;
    }
}
