package com.typinggame.game.domain.game.service.impl;

import com.typinggame.game.domain.game.entity.GameCharTypeConfig;
import com.typinggame.game.domain.game.entity.SystemGameModeConfig;
import com.typinggame.game.domain.game.entity.SystemMonsterConfig;
import com.typinggame.game.domain.game.entity.UserGameModeConfig;
import com.typinggame.game.domain.game.entity.UserMonsterConfig;
import com.typinggame.game.domain.model.service.UserModelService;
import com.typinggame.game.domain.game.repository.GameCharTypeConfigRepository;
import com.typinggame.game.domain.game.repository.GameModeConfigRepository;
import com.typinggame.game.domain.game.repository.SystemMonsterConfigRepository;
import com.typinggame.game.domain.game.repository.UserGameModeConfigRepository;
import com.typinggame.game.domain.game.repository.UserMonsterConfigRepository;
import com.typinggame.game.domain.game.service.UserBootstrapService;
import com.typinggame.game.support.client.UserProfileClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

/**
 * 领域服务实现：承接 Controller/用例编排。
 */
@Service
public class UserBootstrapServiceImpl implements UserBootstrapService {
    private static final String DEFAULT_CHAR_TYPES = "lower,upper,number,punct,operator,chinese,special";
    private static final Logger log = LoggerFactory.getLogger(UserBootstrapServiceImpl.class);

    private final UserProfileClient userProfileClient;
    private final UserModelService userModelService;
    private final UserGameModeConfigRepository userGameModeConfigRepository;
    private final GameModeConfigRepository gameModeConfigRepository;
    private final UserMonsterConfigRepository userMonsterConfigRepository;
    private final SystemMonsterConfigRepository systemMonsterConfigRepository;
    private final GameCharTypeConfigRepository gameCharTypeConfigRepository;

    public UserBootstrapServiceImpl(UserProfileClient userProfileClient,
                                    UserModelService userModelService,
                                    UserGameModeConfigRepository userGameModeConfigRepository,
                                    GameModeConfigRepository gameModeConfigRepository,
                                    UserMonsterConfigRepository userMonsterConfigRepository,
                                    SystemMonsterConfigRepository systemMonsterConfigRepository,
                                    GameCharTypeConfigRepository gameCharTypeConfigRepository) {
        this.userProfileClient = userProfileClient;
        this.userModelService = userModelService;
        this.userGameModeConfigRepository = userGameModeConfigRepository;
        this.gameModeConfigRepository = gameModeConfigRepository;
        this.userMonsterConfigRepository = userMonsterConfigRepository;
        this.systemMonsterConfigRepository = systemMonsterConfigRepository;
        this.gameCharTypeConfigRepository = gameCharTypeConfigRepository;
    }

    @Override
    @Transactional
    public void bootstrapUser(Integer userId) {
        if (userId == null) {
            log.warn("bootstrapUser: userId is null, skip");
            return;
        }
        if (!userProfileClient.exists(userId)) {
            log.warn("bootstrapUser: user {} not found, skip", userId);
            return;
        }
        initUserModelParams(userId);
        initUserGameModeConfigs(userId);
        initUserMonsterConfigs(userId);
        initGameCharTypeConfigs(userId);
    }

    private void initUserModelParams(Integer userId) {
        userModelService.bootstrapUserModelParams(userId);
    }

    private void initUserGameModeConfigs(Integer userId) {
        List<SystemGameModeConfig> systemModes = gameModeConfigRepository.findAll();
        if (systemModes == null || systemModes.isEmpty()) {
            log.warn("No game_mode_configs found, skip for userId={}", userId);
            return;
        }
        for (SystemGameModeConfig sys : systemModes) {
            UserGameModeConfig cfg = new UserGameModeConfig();
            cfg.setUserId(userId);
            cfg.setModeName(sys.getModeName());
            cfg.setMonsterInitNum(sys.getMonster_init_num() != null ? sys.getMonster_init_num() : 3);
            cfg.setMonsterTypePro(sys.getMonster_type_pro() != null
                    ? sys.getMonster_type_pro()
                    : "{\"NORMAL\": 0.5, \"ATTACKER\": 0.2, \"EVASIVE\": 0.15, \"SMART\": 0.15}");
            userGameModeConfigRepository.save(cfg);
        }
    }

    private void initUserMonsterConfigs(Integer userId) {
        List<SystemMonsterConfig> systemMonsters = systemMonsterConfigRepository.findAll();
        if (systemMonsters == null || systemMonsters.isEmpty()) {
            log.warn("No system_monster_configs found, skip for userId={}", userId);
            return;
        }
        Date now = new Date();
        for (SystemMonsterConfig sys : systemMonsters) {
            UserMonsterConfig cfg = new UserMonsterConfig();
            cfg.setUserId(userId);
            cfg.setType(sys.getType());
            cfg.setInitSpeed(sys.getInitSpeed() != null ? BigDecimal.valueOf(sys.getInitSpeed()) : BigDecimal.ONE);
            cfg.setInitStrLength(sys.getInitStrLength() != null ? sys.getInitStrLength() : 3);
            cfg.setUpdatedAt(now);
            userMonsterConfigRepository.save(cfg);
        }
    }

    private void initGameCharTypeConfigs(Integer userId) {
        List<SystemGameModeConfig> systemModes = gameModeConfigRepository.findAll();
        if (systemModes == null || systemModes.isEmpty()) {
            return;
        }
        Date now = new Date();
        for (SystemGameModeConfig sys : systemModes) {
            if (gameCharTypeConfigRepository.findByUserIdAndGameModeId(userId, sys.getId()).isPresent()) {
                continue;
            }
            GameCharTypeConfig cfg = new GameCharTypeConfig();
            cfg.setUserId(userId);
            cfg.setGameModeId(sys.getId());
            cfg.setCharType(DEFAULT_CHAR_TYPES);
            cfg.setCreateTime(now);
            cfg.setUpdateTime(now);
            gameCharTypeConfigRepository.save(cfg);
        }
    }
}
