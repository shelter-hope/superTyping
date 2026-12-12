package com.typinggame.user.controller;

import com.typinggame.user.dto.TrainingGoalRequestDTO;
import com.typinggame.user.dto.TrainingGoalView;
import com.typinggame.user.service.TrainingGoalService;
import com.typinggame.vo.ResultMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 训练目标 Controller：只操作当前登录用户，未登录直接失败避免写错归属。
 */
class TrainingGoalControllerTest {

    private final TrainingGoalService trainingGoalService = mock(TrainingGoalService.class);
    private final TrainingGoalController controller = new TrainingGoalController(trainingGoalService);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void loginAs(int userId) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(String.valueOf(userId), null, List.of()));
    }

    @Test
    void getCurrentGoalReadsCurrentUser() {
        loginAs(7);
        TrainingGoalView view = TrainingGoalView.builder()
                .goalId(1).periodType("WEEK").targetGames(20).targetAccuracy(new BigDecimal("95.0")).build();
        when(trainingGoalService.getCurrentGoal(7)).thenReturn(view);

        ResponseEntity<ResultMessage<TrainingGoalView>> response = controller.getCurrentGoal();

        assertEquals(20, response.getBody().getData().getTargetGames());
    }

    @Test
    void saveCurrentGoalDelegatesRequest() {
        loginAs(7);
        TrainingGoalRequestDTO request = new TrainingGoalRequestDTO();
        request.setPeriodType("MONTH");
        request.setTargetGames(60);
        TrainingGoalView view = TrainingGoalView.builder().goalId(2).build();
        when(trainingGoalService.saveCurrentGoal(7, request)).thenReturn(view);

        assertEquals(2, controller.saveCurrentGoal(request).getBody().getData().getGoalId());
        verify(trainingGoalService).saveCurrentGoal(7, request);
    }

    @Test
    void missingAuthenticationFailsExplicitly() {
        IllegalStateException error = assertThrows(IllegalStateException.class, controller::getCurrentGoal);

        assertEquals("未登录或无法获取用户ID", error.getMessage());
    }
}
