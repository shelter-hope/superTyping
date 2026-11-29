package com.typinggame.user.service.impl;

import com.typinggame.user.entity.UserAppConfig;
import com.typinggame.user.entity.UserInfo;
import com.typinggame.user.repository.UserAppConfigRepository;
import com.typinggame.user.service.UserRegistrationInitService;
import com.typinggame.user.support.client.GameCoreBootstrapClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Date;

/**
 * 注册初始化：user-svc 只写应用偏好；对局/模型/怪物配置委托 game-core bootstrap。
 */
@Service
public class UserRegistrationInitServiceImpl implements UserRegistrationInitService {

    private static final Logger log = LoggerFactory.getLogger(UserRegistrationInitServiceImpl.class);

    private final UserAppConfigRepository userAppConfigRepository;
    private final GameCoreBootstrapClient gameCoreBootstrapClient;

    public UserRegistrationInitServiceImpl(UserAppConfigRepository userAppConfigRepository,
                                           GameCoreBootstrapClient gameCoreBootstrapClient) {
        this.userAppConfigRepository = userAppConfigRepository;
        this.gameCoreBootstrapClient = gameCoreBootstrapClient;
    }

    @Override
    public void initForNewUser(UserInfo user) {
        if (user == null || user.getUserId() == null) {
            log.warn("initForNewUser: user or userId is null, skip");
            return;
        }
        Integer userId = user.getUserId();
        try {
            initUserAppConfig(userId);
        } catch (Exception e) {
            log.error("Init user_app_configs failed for userId={}", userId, e);
        }
        gameCoreBootstrapClient.bootstrapUser(userId);
    }

    protected void initUserAppConfig(Integer userId) {
        UserAppConfig config = new UserAppConfig();
        config.setUserId(userId);
        config.setIsMusic(true);
        config.setIsSoundEffect(true);
        config.setShowGameRecords(true);
        config.setShowRankings(true);
        config.setIsSearchable(true);
        config.setDarkMode(false);
        config.setNotificationsEnabled(true);
        config.setAutoSave(true);
        config.setLanguage("zh-CN");
        config.setFontSize(16);
        config.setTheme("default");
        Date now = new Date();
        config.setCreateTime(now);
        config.setUpdateTime(now);
        userAppConfigRepository.save(config);
        log.debug("Initialized user_app_configs for userId={}", userId);
    }
}
