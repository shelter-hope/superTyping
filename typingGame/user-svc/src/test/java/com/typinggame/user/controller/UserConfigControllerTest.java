package com.typinggame.user.controller;

import com.typinggame.user.dto.UserAppConfigView;
import com.typinggame.user.entity.UserAppConfig;
import com.typinggame.user.service.UserConfigService;
import com.typinggame.vo.ResultMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 用户设置 Controller：身份取自安全上下文，未登录时明确失败而非静默使用空用户。
 */
class UserConfigControllerTest {

    private final UserConfigService userConfigService = mock(UserConfigService.class);
    private final UserConfigController controller = new UserConfigController(userConfigService);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void loginAs(int userId) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(String.valueOf(userId), null, List.of()));
    }

    @Test
    void getConfigMapsCurrentUserConfig() {
        loginAs(7);
        UserAppConfig config = new UserAppConfig();
        config.setConfigId(3);
        config.setUserId(7);
        when(userConfigService.getConfig(7)).thenReturn(config);

        ResponseEntity<ResultMessage<UserAppConfigView>> response = controller.getConfig();

        assertEquals(3, response.getBody().getData().configId());
        assertEquals(7, response.getBody().getData().userId());
    }

    @Test
    void saveConfigReturnsSavedView() {
        loginAs(7);
        UserAppConfig config = new UserAppConfig();
        config.setConfigId(3);
        Map<String, Object> updates = Map.of("darkMode", true);
        when(userConfigService.saveConfig(7, updates)).thenReturn(config);

        assertEquals(3, controller.saveConfig(updates).getBody().getData().configId());
    }

    @Test
    void updateSoundSettingsPassesEnabledFlag() {
        loginAs(7);
        when(userConfigService.updateSoundSettings(7, false)).thenReturn(true);

        ResponseEntity<ResultMessage<Boolean>> response = controller.updateSoundSettings(Map.of("enabled", false));

        assertEquals(true, response.getBody().getData());
        verify(userConfigService).updateSoundSettings(7, false);
    }

    @Test
    void missingAuthenticationFailsExplicitly() {
        IllegalStateException error = assertThrows(IllegalStateException.class, controller::getConfig);

        assertEquals("未登录或无法获取用户ID", error.getMessage());
    }
}
