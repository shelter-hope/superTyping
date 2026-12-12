package com.typinggame.dto.leaderboard;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 排行榜出站 DTO：便捷构造函数用于统计查询投影，字段错位会导致榜单展示错误。
 */
class LeaderboardDTOTest {

    @Test
    void shortConstructorAssignsDisplayFields() {
        Date now = new Date();
        LeaderboardDTO dto = new LeaderboardDTO(7, "小明", "/avatar.png", 900,
                new BigDecimal("88.5"), new BigDecimal("96.2"), now);

        assertEquals(7, dto.getUserId());
        assertEquals("小明", dto.getNickname());
        assertEquals("/avatar.png", dto.getAvatar());
        assertEquals(900, dto.getTotalScore());
        assertEquals(new BigDecimal("88.5"), dto.getAvgSpeed());
        assertEquals(new BigDecimal("96.2"), dto.getAvgAccuracy());
        assertEquals(now, dto.getCreateTime());
        assertNull(dto.getRank());
        assertNull(dto.getUsername());
    }
}
