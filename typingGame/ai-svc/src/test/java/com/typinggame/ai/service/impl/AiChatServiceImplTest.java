package com.typinggame.ai.service.impl;

import com.typinggame.ai.config.AiLlmConfig;
import com.typinggame.ai.repository.AiChatMessageRepository;
import com.typinggame.ai.repository.AiConversationRepository;
import com.typinggame.ai.service.AiService;
import com.typinggame.ai.support.ai.AiCompletionGateway;
import com.typinggame.ai.support.client.UserProfileClient;
import com.typinggame.ai.support.quota.AiQuotaGuard;
import com.typinggame.ai.support.safety.AiContentSafetyGuard;
import com.typinggame.dto.ai.AiChatRequestDTO;
import com.typinggame.dto.ai.AiChatResponseDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class AiChatServiceImplTest {

    @Mock
    private AiConversationRepository conversationRepository;

    @Mock
    private AiChatMessageRepository messageRepository;

    @Mock
    private UserProfileClient userProfileClient;

    @Mock
    private AiService aiService;

    @Mock
    private AiCompletionGateway aiCompletionGateway;

    @Mock
    private AiLlmConfig.AiLlmProperties aiLlmProperties;

    @Mock
    private AiQuotaGuard aiQuotaGuard;

    @Mock
    private AiContentSafetyGuard aiContentSafetyGuard;

    @InjectMocks
    private AiChatServiceImpl aiChatService;

    @Test
    void rejectsBlankMessageWithoutTouchingStorage() {
        AiChatRequestDTO request = new AiChatRequestDTO();
        request.setMessage("   ");

        AiChatResponseDTO response = aiChatService.chat(7, request);

        assertThat(response.getReply()).isEqualTo("请输入有效内容。");
        assertThat(response.getConversationId()).isZero();
        verifyNoInteractions(conversationRepository, messageRepository, userProfileClient, aiCompletionGateway);
    }

    @Test
    void rejectsFlaggedContentWithoutTouchingStorageOrQuota() {
        AiChatRequestDTO request = new AiChatRequestDTO();
        request.setMessage("flagged");
        org.mockito.Mockito.when(aiContentSafetyGuard.rejectReason("flagged"))
                .thenReturn("输入包含不当内容，请调整后再试。");

        AiChatResponseDTO response = aiChatService.chat(7, request);

        assertThat(response.getReply()).isEqualTo("输入包含不当内容，请调整后再试。");
        assertThat(response.getConversationId()).isZero();
        verifyNoInteractions(conversationRepository, messageRepository, aiCompletionGateway, aiQuotaGuard);
    }

    @Test
    void rejectsMissingRequest() {
        AiChatResponseDTO response = aiChatService.chat(7, null);

        assertThat(response.getReply()).isEqualTo("请输入有效内容。");
        assertThat(response.getConversationId()).isZero();
        verifyNoInteractions(conversationRepository, messageRepository, aiCompletionGateway);
    }
}
