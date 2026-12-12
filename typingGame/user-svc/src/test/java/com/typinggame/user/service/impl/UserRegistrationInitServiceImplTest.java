package com.typinggame.user.service.impl;

import com.typinggame.user.entity.UserAppConfig;
import com.typinggame.user.entity.UserInfo;
import com.typinggame.user.repository.UserAppConfigRepository;
import com.typinggame.user.support.client.GameCoreBootstrapClient;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 注册初始化契约：偏好默认值只由 user-svc 写，game-core bootstrap 属旁路；
 * 偏好写失败必须降级记录而不能阻断 bootstrap。
 */
class UserRegistrationInitServiceImplTest {

    private final UserAppConfigRepository userAppConfigRepository = mock(UserAppConfigRepository.class);
    private final GameCoreBootstrapClient gameCoreBootstrapClient = mock(GameCoreBootstrapClient.class);
    private final UserRegistrationInitServiceImpl service =
            new UserRegistrationInitServiceImpl(userAppConfigRepository, gameCoreBootstrapClient);

    @Test
    void skipsNullUserOrMissingUserId() {
        service.initForNewUser(null);
        service.initForNewUser(new UserInfo());

        verify(userAppConfigRepository, never()).save(any());
        verify(gameCoreBootstrapClient, never()).bootstrapUser(any());
    }

    @Test
    void writesDefaultAppConfigAndBootstrapsGameCore() {
        UserInfo user = new UserInfo();
        user.setUserId(7);

        service.initForNewUser(user);

        ArgumentCaptor<UserAppConfig> saved = ArgumentCaptor.forClass(UserAppConfig.class);
        verify(userAppConfigRepository).save(saved.capture());
        UserAppConfig config = saved.getValue();
        assertEquals(7, config.getUserId());
        assertTrue(config.getIsMusic());
        assertTrue(config.getIsSoundEffect());
        assertTrue(config.getShowGameRecords());
        assertTrue(config.getShowRankings());
        assertTrue(config.getIsSearchable());
        assertFalse(config.getDarkMode());
        assertTrue(config.getNotificationsEnabled());
        assertTrue(config.getAutoSave());
        assertEquals("zh-CN", config.getLanguage());
        assertEquals(16, config.getFontSize());
        assertEquals("default", config.getTheme());
        assertNotNull(config.getCreateTime());
        assertNotNull(config.getUpdateTime());

        verify(gameCoreBootstrapClient).bootstrapUser(7);
    }

    @Test
    void configFailureDoesNotBlockGameCoreBootstrap() {
        UserInfo user = new UserInfo();
        user.setUserId(8);
        when(userAppConfigRepository.save(any())).thenThrow(new IllegalStateException("db down"));

        service.initForNewUser(user);

        verify(gameCoreBootstrapClient).bootstrapUser(8);
    }
}
