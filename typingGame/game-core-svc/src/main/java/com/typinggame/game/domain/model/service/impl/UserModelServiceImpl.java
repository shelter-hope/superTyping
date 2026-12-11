package com.typinggame.game.domain.model.service.impl;

import com.typinggame.game.domain.model.entity.ModelInitParams;
import com.typinggame.game.domain.model.entity.UserModelAdaptLog;
import com.typinggame.game.domain.model.entity.UserModelParams;
import com.typinggame.game.domain.model.repository.ModelInitParamsRepository;
import com.typinggame.game.domain.model.repository.UserModelAdaptLogRepository;
import com.typinggame.game.domain.model.repository.UserModelParamsRepository;
import com.typinggame.game.domain.model.service.UserModelService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.Date;
import java.util.List;
import java.util.Optional;

/**
 * 用户模型参数门面实现：只做参数读取、落库与初始化映射，算法计算仍留在调用方或模型域内。
 */
@Service
public class UserModelServiceImpl implements UserModelService {

    private final UserModelParamsRepository userModelParamsRepository;
    private final ModelInitParamsRepository modelInitParamsRepository;
    private final UserModelAdaptLogRepository userModelAdaptLogRepository;

    public UserModelServiceImpl(UserModelParamsRepository userModelParamsRepository,
                                ModelInitParamsRepository modelInitParamsRepository,
                                UserModelAdaptLogRepository userModelAdaptLogRepository) {
        this.userModelParamsRepository = userModelParamsRepository;
        this.modelInitParamsRepository = modelInitParamsRepository;
        this.userModelAdaptLogRepository = userModelAdaptLogRepository;
    }

    @Override
    public Optional<UserModelParams> findUserModelParams(Integer userId, String gameMode) {
        return userModelParamsRepository.findByUserIdAndGameMode(userId, gameMode);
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
            if (userModelParamsRepository.findByUserIdAndGameMode(userId, init.getGameMode()).isPresent()) {
                continue;
            }
            userModelParamsRepository.save(mapToUserModelParams(init, userId));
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
