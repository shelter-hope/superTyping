package com.typinggame.user.support;

import com.typinggame.dto.user.UserProfileDTO;
import com.typinggame.user.dto.UserAppConfigView;
import com.typinggame.user.entity.UserAppConfig;
import com.typinggame.user.entity.UserInfo;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 用户域出站映射：Controller 只经此处转 DTO，字段错位会直接泄漏到前端档案与设置页。
 */
class UserViewMapperTest {

    @Test
    void toProfileCopiesDisplayAndStatsFields() {
        UserInfo user = new UserInfo();
        user.setUserId(7);
        user.setUsername("ann");
        user.setNickname("小安");
        user.setSignature("签名");
        user.setAvatar("/a.png");
        user.setRole("user");
        user.setStatus(1);
        user.setEnabled(true);
        user.setBestScore(900);
        user.setBestRound(12);
        user.setBestSpeed(new BigDecimal("88.5"));
        user.setBestAccuracy(new BigDecimal("96.2"));
        user.setAvgSpeed(new BigDecimal("70.1"));
        user.setAvgAccuracy(new BigDecimal("93.4"));
        user.setPeakAccuracy(new BigDecimal("99.0"));
        user.setGameNum(30);
        user.setPassword("secret");

        UserProfileDTO dto = UserViewMapper.toProfile(user);

        assertEquals(7, dto.getUserId());
        assertEquals("ann", dto.getUsername());
        assertEquals("小安", dto.getNickname());
        assertEquals("签名", dto.getSignature());
        assertEquals("/a.png", dto.getAvatar());
        assertEquals("user", dto.getRole());
        assertEquals(1, dto.getStatus());
        assertEquals(true, dto.getEnabled());
        assertEquals(900, dto.getBestScore());
        assertEquals(12, dto.getBestRound());
        assertEquals(new BigDecimal("88.5"), dto.getBestSpeed());
        assertEquals(new BigDecimal("96.2"), dto.getBestAccuracy());
        assertEquals(new BigDecimal("70.1"), dto.getAvgSpeed());
        assertEquals(new BigDecimal("93.4"), dto.getAvgAccuracy());
        assertEquals(new BigDecimal("99.0"), dto.getPeakAccuracy());
        assertEquals(30, dto.getGameNum());
    }

    @Test
    void toProfileOfNullIsNull() {
        assertNull(UserViewMapper.toProfile(null));
    }

    @Test
    void toConfigViewCopiesAllSettings() {
        Date created = new Date(1000L);
        Date updated = new Date(2000L);
        UserAppConfig config = new UserAppConfig();
        config.setConfigId(3);
        config.setUserId(7);
        config.setIsMusic(true);
        config.setIsSoundEffect(false);
        config.setShowGameRecords(true);
        config.setShowRankings(false);
        config.setIsSearchable(true);
        config.setDarkMode(true);
        config.setNotificationsEnabled(false);
        config.setAutoSave(true);
        config.setLanguage("zh-CN");
        config.setFontSize(16);
        config.setTheme("dark");
        config.setCreateTime(created);
        config.setUpdateTime(updated);

        UserAppConfigView view = UserViewMapper.toConfigView(config);

        assertEquals(3, view.configId());
        assertEquals(7, view.userId());
        assertEquals(true, view.isMusic());
        assertEquals(false, view.isSoundEffect());
        assertEquals(true, view.showGameRecords());
        assertEquals(false, view.showRankings());
        assertEquals(true, view.isSearchable());
        assertEquals(true, view.darkMode());
        assertEquals(false, view.notificationsEnabled());
        assertEquals(true, view.autoSave());
        assertEquals("zh-CN", view.language());
        assertEquals(16, view.fontSize());
        assertEquals("dark", view.theme());
        assertEquals(created, view.createTime());
        assertEquals(updated, view.updateTime());
    }

    @Test
    void toConfigViewOfNullIsNull() {
        assertNull(UserViewMapper.toConfigView(null));
    }
}
