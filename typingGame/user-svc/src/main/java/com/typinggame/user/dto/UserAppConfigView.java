package com.typinggame.user.dto;

import java.util.Date;

/**
 * 用户应用配置对外视图（不含 JPA 映射）。
 */
public record UserAppConfigView(
        Integer configId,
        Integer userId,
        Boolean isMusic,
        Boolean isSoundEffect,
        Boolean showGameRecords,
        Boolean showRankings,
        Boolean isSearchable,
        Boolean darkMode,
        Boolean notificationsEnabled,
        Boolean autoSave,
        String language,
        Integer fontSize,
        String theme,
        Date createTime,
        Date updateTime
) {
}
