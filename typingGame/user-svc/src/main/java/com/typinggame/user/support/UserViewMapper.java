package com.typinggame.user.support;

import com.typinggame.dto.user.UserProfileDTO;
import com.typinggame.user.dto.UserAppConfigView;
import com.typinggame.user.entity.UserAppConfig;
import com.typinggame.user.entity.UserInfo;

/**
 * 用户域实体 → 对外 DTO 映射（Controller 出站用）。
 */
public final class UserViewMapper {
    private UserViewMapper() {
    }

    public static UserProfileDTO toProfile(UserInfo user) {
        if (user == null) {
            return null;
        }
        return UserProfileDTO.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .nickname(user.getNickname())
                .signature(user.getSignature())
                .avatar(user.getAvatar())
                .role(user.getRole())
                .status(user.getStatus())
                .enabled(user.getEnabled())
                .bestScore(user.getBestScore())
                .bestRound(user.getBestRound())
                .bestSpeed(user.getBestSpeed())
                .bestAccuracy(user.getBestAccuracy())
                .avgSpeed(user.getAvgSpeed())
                .avgAccuracy(user.getAvgAccuracy())
                .peakAccuracy(user.getPeakAccuracy())
                .gameNum(user.getGameNum())
                .build();
    }

    public static UserAppConfigView toConfigView(UserAppConfig config) {
        if (config == null) {
            return null;
        }
        return new UserAppConfigView(
                config.getConfigId(),
                config.getUserId(),
                config.getIsMusic(),
                config.getIsSoundEffect(),
                config.getShowGameRecords(),
                config.getShowRankings(),
                config.getIsSearchable(),
                config.getDarkMode(),
                config.getNotificationsEnabled(),
                config.getAutoSave(),
                config.getLanguage(),
                config.getFontSize(),
                config.getTheme(),
                config.getCreateTime(),
                config.getUpdateTime()
        );
    }
}
