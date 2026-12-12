package com.typinggame.user.service.impl;

import com.typinggame.user.entity.UserAppConfig;
import com.typinggame.user.repository.UserAppConfigRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 用户应用配置契约：缺失时生成默认值、局部更新的类型/范围校验、
 * 音效组合开关，以及更新操作对未识别字段的忽略行为。
 */
@ExtendWith(MockitoExtension.class)
class UserConfigServiceImplTest {

    @Mock
    private UserAppConfigRepository userAppConfigRepository;

    @InjectMocks
    private UserConfigServiceImpl service;

    @Test
    void getConfigCreatesDefaultWhenMissing() {
        when(userAppConfigRepository.findByUserId(7)).thenReturn(Optional.empty());
        when(userAppConfigRepository.save(any(UserAppConfig.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        UserAppConfig config = service.getConfig(7);

        assertThat(config.getUserId()).isEqualTo(7);
        assertThat(config.getIsMusic()).isTrue();
        assertThat(config.getIsSoundEffect()).isTrue();
        assertThat(config.getShowGameRecords()).isTrue();
        assertThat(config.getShowRankings()).isTrue();
        assertThat(config.getIsSearchable()).isTrue();
        assertThat(config.getDarkMode()).isFalse();
        assertThat(config.getNotificationsEnabled()).isTrue();
        assertThat(config.getAutoSave()).isTrue();
        assertThat(config.getLanguage()).isEqualTo("zh-CN");
        assertThat(config.getFontSize()).isEqualTo(16);
        assertThat(config.getTheme()).isEqualTo("default");
        assertThat(config.getCreateTime()).isNotNull();
        assertThat(config.getUpdateTime()).isNotNull();
        verify(userAppConfigRepository).save(config);
    }

    @Test
    void getConfigReturnsExistingWithoutSaving() {
        UserAppConfig existing = new UserAppConfig();
        existing.setUserId(7);
        when(userAppConfigRepository.findByUserId(7)).thenReturn(Optional.of(existing));

        assertThat(service.getConfig(7)).isSameAs(existing);
        verify(userAppConfigRepository, never()).save(any());
    }

    @Test
    void saveConfigWithEmptyUpdatesReturnsCurrentConfig() {
        UserAppConfig existing = new UserAppConfig();
        when(userAppConfigRepository.findByUserId(7)).thenReturn(Optional.of(existing));

        assertThat(service.saveConfig(7, null)).isSameAs(existing);
        assertThat(service.saveConfig(7, Map.of())).isSameAs(existing);
        verify(userAppConfigRepository, never()).save(any());
    }

    @Test
    void saveConfigAppliesFlagsStringsAndFontSize() {
        UserAppConfig existing = new UserAppConfig();
        existing.setIsMusic(true);
        existing.setLanguage("zh-CN");
        existing.setTheme("default");
        existing.setFontSize(16);
        when(userAppConfigRepository.findByUserId(7)).thenReturn(Optional.of(existing));
        when(userAppConfigRepository.save(existing)).thenReturn(existing);

        Map<String, Object> updates = new HashMap<>();
        updates.put("isMusic", false);
        updates.put("showGameRecords", false);
        updates.put("showRankings", false);
        updates.put("isSearchable", false);
        updates.put("darkMode", true);
        updates.put("notificationsEnabled", false);
        updates.put("autoSave", false);
        updates.put("language", " en ");
        updates.put("theme", "dark");
        updates.put("fontSize", 20);
        updates.put("unknownKey", "ignored");

        UserAppConfig saved = service.saveConfig(7, updates);

        assertThat(saved.getIsMusic()).isFalse();
        assertThat(saved.getShowGameRecords()).isFalse();
        assertThat(saved.getShowRankings()).isFalse();
        assertThat(saved.getIsSearchable()).isFalse();
        assertThat(saved.getDarkMode()).isTrue();
        assertThat(saved.getNotificationsEnabled()).isFalse();
        assertThat(saved.getAutoSave()).isFalse();
        assertThat(saved.getLanguage()).isEqualTo("en");
        assertThat(saved.getTheme()).isEqualTo("dark");
        assertThat(saved.getFontSize()).isEqualTo(20);
        assertThat(saved.getUpdateTime()).isNotNull();
    }

    @Test
    void saveConfigSoundEnabledControlsBothSwitches() {
        UserAppConfig existing = new UserAppConfig();
        existing.setIsMusic(true);
        existing.setIsSoundEffect(true);
        when(userAppConfigRepository.findByUserId(7)).thenReturn(Optional.of(existing));
        when(userAppConfigRepository.save(existing)).thenReturn(existing);

        service.saveConfig(7, Map.of("soundEnabled", false));

        assertThat(existing.getIsMusic()).isFalse();
        assertThat(existing.getIsSoundEffect()).isFalse();
    }

    @Test
    void saveConfigRejectsNonBooleanFlag() {
        when(userAppConfigRepository.findByUserId(7)).thenReturn(Optional.of(new UserAppConfig()));

        assertThatThrownBy(() -> service.saveConfig(7, Map.of("darkMode", "yes")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("darkMode");
    }

    @Test
    void saveConfigRejectsFontSizeOutOfRange() {
        when(userAppConfigRepository.findByUserId(7)).thenReturn(Optional.of(new UserAppConfig()));

        assertThatThrownBy(() -> service.saveConfig(7, Map.of("fontSize", 11)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("12到32");
        assertThatThrownBy(() -> service.saveConfig(7, Map.of("fontSize", 33)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("12到32");
    }

    @Test
    void saveConfigIgnoresNonNumericFontSizeAndNullString() {
        UserAppConfig existing = new UserAppConfig();
        existing.setFontSize(16);
        existing.setLanguage("zh-CN");
        when(userAppConfigRepository.findByUserId(7)).thenReturn(Optional.of(existing));
        when(userAppConfigRepository.save(existing)).thenReturn(existing);

        Map<String, Object> updates = new HashMap<>();
        updates.put("fontSize", "big");
        updates.put("language", null);
        service.saveConfig(7, updates);

        assertThat(existing.getFontSize()).isEqualTo(16);
        assertThat(existing.getLanguage()).isEqualTo("zh-CN");
    }

    @Test
    void saveConfigRejectsOverlongLanguageAndTheme() {
        when(userAppConfigRepository.findByUserId(7)).thenReturn(Optional.of(new UserAppConfig()));

        assertThatThrownBy(() -> service.saveConfig(7, Map.of("language", "12345678901")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("language");
        assertThatThrownBy(() -> service.saveConfig(7, Map.of("theme", "123456789012345678901")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("theme");
    }

    @Test
    void updateSoundSettingsRequiresExplicitFlag() {
        assertThatThrownBy(() -> service.updateSoundSettings(7, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("音效开关不能为空");
    }

    @Test
    void updateSoundSettingsAppliesToBothSwitches() {
        UserAppConfig existing = new UserAppConfig();
        existing.setIsMusic(true);
        existing.setIsSoundEffect(true);
        when(userAppConfigRepository.findByUserId(7)).thenReturn(Optional.of(existing));

        assertThat(service.updateSoundSettings(7, false)).isTrue();

        assertThat(existing.getIsMusic()).isFalse();
        assertThat(existing.getIsSoundEffect()).isFalse();
        assertThat(existing.getUpdateTime()).isNotNull();
        verify(userAppConfigRepository).save(existing);
    }
}
