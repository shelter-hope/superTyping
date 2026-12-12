package com.typinggame.game.domain.leaderboard.controller;

import com.typinggame.dto.leaderboard.LeaderboardDTO;
import com.typinggame.game.domain.leaderboard.service.LeaderboardService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 排行榜公开入口：总榜/周期榜/搜索/他人详情透传，我的排名取登录身份。
 */
class LeaderboardControllerTest {

    private static final Integer SELF_ID = 42;

    private final LeaderboardService leaderboardService = mock(LeaderboardService.class);
    private LeaderboardController controller;

    @BeforeEach
    void setUp() {
        controller = new LeaderboardController(leaderboardService);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(String.valueOf(SELF_ID), null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void globalLeaderboardForwardsModeAndLimit() {
        LeaderboardDTO row = mock(LeaderboardDTO.class);
        when(leaderboardService.getGlobalLeaderboard("limit", 20)).thenReturn(List.of(row));

        assertEquals(List.of(row), controller.getLeaderboard("limit", 20).getBody().getData());
    }

    @Test
    void myRankUsesAuthenticatedUser() {
        LeaderboardDTO row = mock(LeaderboardDTO.class);
        when(leaderboardService.getMyRank(SELF_ID, "endless")).thenReturn(row);

        assertSame(row, controller.getMyRank("endless").getBody().getData());
    }

    @Test
    void periodLeaderboardForwardsParams() {
        when(leaderboardService.getLeaderboardByPeriod("endless", "week", 10)).thenReturn(List.of());

        assertEquals(List.of(), controller.getLeaderboardByPeriod("endless", "week", 10).getBody().getData());
    }

    @Test
    void searchForwardsKeyword() {
        when(leaderboardService.searchLeaderboard("小明", "endless")).thenReturn(List.of());

        assertEquals(List.of(), controller.searchLeaderboard("小明", "endless").getBody().getData());
    }

    @Test
    void detailsAllowQueryingOtherUsers() {
        LeaderboardDTO row = mock(LeaderboardDTO.class);
        when(leaderboardService.getUserDetails(7, "endless")).thenReturn(row);

        assertSame(row, controller.getDetails(7, "endless").getBody().getData());
        verify(leaderboardService).getUserDetails(7, "endless");
    }
}
