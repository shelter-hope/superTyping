package com.typinggame.ai.controller;

import com.typinggame.ai.dto.AiChatMessageItemDTO;
import com.typinggame.ai.dto.AiConversationItemDTO;
import com.typinggame.ai.service.AiChatService;
import com.typinggame.ai.service.AiConversationQueryService;
import com.typinggame.ai.service.AiService;
import com.typinggame.ai.support.quota.AiQuotaGuard;
import com.typinggame.dto.ai.AiChatRequestDTO;
import com.typinggame.dto.ai.AiChatResponseDTO;
import com.typinggame.dto.ai.AiQuotaDTO;
import com.typinggame.dto.ai.AiTrainingSummaryDTO;
import com.typinggame.dto.common.PageResponse;
import com.typinggame.vo.ResultMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AI 公开接口：用户身份必须来自安全上下文，且会话删除等写操作只作用于本人。
 */
class AiControllerTest {

    private final AiService aiService = mock(AiService.class);
    private final AiChatService aiChatService = mock(AiChatService.class);
    private final AiConversationQueryService queryService = mock(AiConversationQueryService.class);
    private final AiQuotaGuard quotaGuard = mock(AiQuotaGuard.class);
    private final AiController controller = new AiController();

    AiControllerTest() {
        ReflectionTestUtils.setField(controller, "aiService", aiService);
        ReflectionTestUtils.setField(controller, "aiChatService", aiChatService);
        ReflectionTestUtils.setField(controller, "aiConversationQueryService", queryService);
        ReflectionTestUtils.setField(controller, "aiQuotaGuard", quotaGuard);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("7", null, List.of()));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void quotaUsesCurrentUser() {
        AiQuotaDTO quota = AiQuotaDTO.builder().dailyMessageLimit(50).remainingMessages(49).build();
        when(quotaGuard.snapshot(7)).thenReturn(quota);

        ResponseEntity<ResultMessage<AiQuotaDTO>> response = controller.getQuota();

        assertEquals(49, response.getBody().getData().getRemainingMessages());
    }

    @Test
    void trainingSummaryUsesCurrentUser() {
        AiTrainingSummaryDTO summary = AiTrainingSummaryDTO.builder().suggestedMode("endless").build();
        when(aiService.getTrainingSummary(7)).thenReturn(summary);

        assertEquals("endless", controller.getTrainingSummary().getBody().getData().getSuggestedMode());
    }

    @Test
    void chatDelegatesToChatService() {
        AiChatRequestDTO request = new AiChatRequestDTO();
        request.setMessage("怎么练");
        AiChatResponseDTO reply = AiChatResponseDTO.builder().reply("多练").conversationId(2).build();
        when(aiChatService.chat(7, request)).thenReturn(reply);

        ResponseEntity<ResultMessage<AiChatResponseDTO>> response = controller.chat(request);

        assertEquals("多练", response.getBody().getData().getReply());
    }

    @Test
    void conversationListUsesPagingParameters() {
        PageResponse<AiConversationItemDTO> page = PageResponse.of(List.of(), 0, 1, 20);
        when(queryService.listConversations(7, 1, 20)).thenReturn(page);

        assertTrue(controller.listConversations(1, 20).getBody().getData().getItems().isEmpty());
    }

    @Test
    void deleteConversationPassesCurrentUser() {
        ResponseEntity<ResultMessage<Boolean>> response = controller.deleteConversation(3);

        assertEquals(true, response.getBody().getData());
        verify(aiChatService).deleteConversation(7, 3);
    }

    @Test
    void messagePageUsesConversationAndPaging() {
        PageResponse<AiChatMessageItemDTO> page = PageResponse.of(List.of(), 0, 1, 50);
        when(queryService.listMessages(7, 3, 1, 50)).thenReturn(page);

        assertTrue(controller.listConversationMessages(3, 1, 50).getBody().getData().getItems().isEmpty());
    }
}
