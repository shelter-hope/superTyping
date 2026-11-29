package com.typinggame.user.service;

import com.typinggame.user.entity.UserAppConfig;

import java.util.Map;

/**
 * 领域服务接口。
 */
public interface UserConfigService {
    UserAppConfig getConfig(Integer userId);

    UserAppConfig saveConfig(Integer userId, Map<String, Object> updates);

    boolean updateSoundSettings(Integer userId, Boolean enabled);
}
