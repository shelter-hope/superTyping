package com.typinggame.game.domain.stats.controller;

import com.typinggame.dto.stats.CharacterStatsBatchUpdateDTO;
import com.typinggame.game.domain.stats.dto.CharacterStatsView;
import com.typinggame.game.domain.stats.entity.CharacterStats;
import com.typinggame.game.domain.stats.service.CharacterStatsService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 字符统计公开入口：写操作只落登录用户，查询出站统一转 View。
 */
class CharacterStatsControllerTest {

    private static final Integer SELF_ID = 42;

    private final CharacterStatsService characterStatsService = mock(CharacterStatsService.class);
    private CharacterStatsController controller;

    @BeforeEach
    void setUp() {
        controller = new CharacterStatsController(characterStatsService);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(String.valueOf(SELF_ID), null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void batchUpdateUsesAuthenticatedUser() {
        CharacterStatsBatchUpdateDTO batch = new CharacterStatsBatchUpdateDTO();

        controller.batchUpdate(batch);

        verify(characterStatsService).batchUpdate(SELF_ID, batch);
        assertNull(controller.batchUpdate(batch).getBody().getData());
    }

    @Test
    void myStatsMapsEntityToView() {
        CharacterStats stats = new CharacterStats();
        stats.setStatId(1);
        stats.setUserId(SELF_ID);
        stats.setCharValue("a");
        stats.setCharType("lower");
        stats.setTotalAttempts(10);
        stats.setCorrectAttempts(9);
        stats.setErrorCount(1);
        stats.setAverageAccuracy(BigDecimal.valueOf(90));
        stats.setUpdateTime(new Date(0));
        when(characterStatsService.getUserStats(SELF_ID)).thenReturn(List.of(stats));

        List<CharacterStatsView> views = controller.getMyStats().getBody().getData();

        assertEquals(1, views.size());
        assertEquals("a", views.get(0).charValue());
        assertEquals(1, views.get(0).errorCount());
        assertEquals(BigDecimal.valueOf(90), views.get(0).averageAccuracy());
    }

    @Test
    void weakCharsForwardsLimit() {
        when(characterStatsService.getWeakChars(SELF_ID, 3)).thenReturn(List.of());

        assertTrue(controller.getWeakChars(3).getBody().getData().isEmpty());
        verify(characterStatsService).getWeakChars(SELF_ID, 3);
    }
}
