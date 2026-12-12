package com.typinggame.game.domain.stats.controller;

import com.typinggame.dto.stats.ErrorComparisonDTO;
import com.typinggame.dto.stats.KeyConfusionPairDTO;
import com.typinggame.dto.stats.PeriodComparisonDTO;
import com.typinggame.dto.stats.RoundComparisonDTO;
import com.typinggame.dto.stats.RoundTrendPointDTO;
import com.typinggame.dto.stats.TrainingPackDTO;
import com.typinggame.dto.stats.TrainingSuggestionDTO;
import com.typinggame.dto.stats.TrendPointDTO;
import com.typinggame.dto.stats.TypingBehaviorDTO;
import com.typinggame.game.domain.stats.service.KeyConfusionService;
import com.typinggame.game.domain.stats.service.RoundComparisonService;
import com.typinggame.game.domain.stats.service.StatsService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 统计公开入口契约：全部查询强制本人（越权 403），参数原样下沉到领域服务。
 */
class StatsControllerTest {

    private static final Integer SELF_ID = 42;

    private final StatsService statsService = mock(StatsService.class);
    private final KeyConfusionService keyConfusionService = mock(KeyConfusionService.class);
    private final RoundComparisonService roundComparisonService = mock(RoundComparisonService.class);
    private StatsController controller;

    @BeforeEach
    void setUp() {
        controller = new StatsController(statsService, keyConfusionService, roundComparisonService);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(String.valueOf(SELF_ID), null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void typingBehaviorReturnsOwnData() {
        TypingBehaviorDTO dto = new TypingBehaviorDTO();
        when(statsService.analyzeTypingBehavior(SELF_ID)).thenReturn(dto);

        assertSame(dto, controller.analyzeTypingBehavior(SELF_ID).getBody().getData());
    }

    @Test
    void trendEndpointsForwardRangeParameters() {
        TrendPointDTO point = new TrendPointDTO();
        when(statsService.getProgressTrend(SELF_ID, "month")).thenReturn(List.of(point));
        when(statsService.getTrendData(SELF_ID, "all")).thenReturn(List.of(point));
        when(statsService.getSpeedTrend(SELF_ID, "week")).thenReturn(List.of(point));
        when(statsService.getAccuracyTrend(SELF_ID, "week")).thenReturn(List.of(point));

        assertEquals(List.of(point), controller.getProgressTrend(SELF_ID, "month").getBody().getData());
        assertEquals(List.of(point), controller.getTrendData(SELF_ID, "all").getBody().getData());
        assertEquals(List.of(point), controller.getSpeedTrend(SELF_ID, "week").getBody().getData());
        assertEquals(List.of(point), controller.getAccuracyTrend(SELF_ID, "week").getBody().getData());
    }

    @Test
    void suggestionAndPackReturnOwnData() {
        TrainingSuggestionDTO suggestion = new TrainingSuggestionDTO();
        TrainingPackDTO pack = new TrainingPackDTO();
        when(statsService.getTrainingSuggestions(SELF_ID)).thenReturn(suggestion);
        when(statsService.getTrainingPack(SELF_ID)).thenReturn(pack);

        assertSame(suggestion, controller.getTrainingSuggestions(SELF_ID).getBody().getData());
        assertSame(pack, controller.getTrainingPack(SELF_ID).getBody().getData());
    }

    @Test
    void roundTrendForwardsLimit() {
        RoundTrendPointDTO point = new RoundTrendPointDTO();
        when(statsService.getRoundTrend(SELF_ID, "week", 30)).thenReturn(List.of(point));

        assertEquals(List.of(point), controller.getRoundTrend(SELF_ID, "week", 30).getBody().getData());
    }

    @Test
    void errorAndPeriodComparisonForwardPeriod() {
        ErrorComparisonDTO error = new ErrorComparisonDTO();
        PeriodComparisonDTO period = new PeriodComparisonDTO();
        when(statsService.getErrorComparison(SELF_ID)).thenReturn(error);
        when(statsService.getPeriodComparison(SELF_ID, "month")).thenReturn(period);

        assertSame(error, controller.getErrorComparison(SELF_ID).getBody().getData());
        assertSame(period, controller.getPeriodComparison(SELF_ID, "month").getBody().getData());
    }

    @Test
    void roundComparisonUsesAuthenticatedUser() {
        RoundComparisonDTO dto = new RoundComparisonDTO();
        when(roundComparisonService.getComparison(SELF_ID, 7)).thenReturn(dto);

        assertSame(dto, controller.getRoundComparison(7).getBody().getData());
        verify(roundComparisonService).getComparison(SELF_ID, 7);
    }

    @Test
    void keyConfusionForwardsLimit() {
        KeyConfusionPairDTO pair = new KeyConfusionPairDTO();
        when(keyConfusionService.getTopConfusions(SELF_ID, 3)).thenReturn(List.of(pair));

        assertEquals(List.of(pair), controller.getKeyConfusion(SELF_ID, 3).getBody().getData());
    }

    @Test
    void rejectsOtherUsersData() {
        assertThrows(AccessDeniedException.class, () -> controller.getProgressTrend(7, "week"));
        assertThrows(AccessDeniedException.class, () -> controller.analyzeTypingBehavior(7));
        verifyNoInteractions(statsService);
    }

    @Test
    void rejectsNullUserId() {
        assertThrows(AccessDeniedException.class, () -> controller.getProgressTrend(null, "week"));
    }
}
