package com.typinggame.ai.service.impl;

import com.typinggame.ai.config.AiLlmConfig;
import com.typinggame.ai.entity.AiChatMessage;
import com.typinggame.ai.entity.AiConversation;
import com.typinggame.ai.repository.AiChatMessageRepository;
import com.typinggame.ai.repository.AiConversationRepository;
import com.typinggame.ai.service.AiService;
import com.typinggame.ai.support.ai.AiCompletionGateway;
import com.typinggame.ai.support.ai.AiCompletionResult;
import com.typinggame.ai.support.client.UserProfileClient;
import com.typinggame.ai.support.quota.AiQuotaGuard;
import com.typinggame.ai.support.safety.AiContentSafetyGuard;
import com.typinggame.ai.support.usage.AiUsageRecorder;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.ai.AiChatRequestDTO;
import com.typinggame.dto.ai.AiChatResponseDTO;
import com.typinggame.dto.ai.AiTrainingSummaryDTO;
import com.typinggame.dto.user.UserProfileDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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

    @Mock
    private AiUsageRecorder aiUsageRecorder;

    @InjectMocks
    private AiChatServiceImpl aiChatService;

    @Test
    void rejectsBlankMessageWithoutTouchingStorage() {
        AiChatRequestDTO request = new AiChatRequestDTO();
        request.setMessage("   ");

        AiChatResponseDTO response = aiChatService.chat(7, request);

        assertThat(response.getReply()).isEqualTo("请输入有效内容。");
        assertThat(response.getConversationId()).isZero();
        verifyNoInteractions(conversationRepository, messageRepository, userProfileClient,
                aiCompletionGateway, aiUsageRecorder);
    }

    @Test
    void rejectsFlaggedContentWithoutTouchingStorageOrQuota() {
        AiChatRequestDTO request = new AiChatRequestDTO();
        request.setMessage("flagged");
        when(aiContentSafetyGuard.rejectReason("flagged"))
                .thenReturn("输入包含不当内容，请调整后再试。");

        AiChatResponseDTO response = aiChatService.chat(7, request);

        assertThat(response.getReply()).isEqualTo("输入包含不当内容，请调整后再试。");
        assertThat(response.getConversationId()).isZero();
        verifyNoInteractions(conversationRepository, messageRepository, aiCompletionGateway,
                aiQuotaGuard, aiUsageRecorder);
    }

    @Test
    void rejectsMissingRequest() {
        AiChatResponseDTO response = aiChatService.chat(7, null);

        assertThat(response.getReply()).isEqualTo("请输入有效内容。");
        assertThat(response.getConversationId()).isZero();
        verifyNoInteractions(conversationRepository, messageRepository, aiCompletionGateway, aiUsageRecorder);
    }

    @Test
    void recordsUsageWithActualProviderAndTokensAfterSuccess() {
        AiChatRequestDTO request = new AiChatRequestDTO();
        request.setMessage("你好");
        when(aiContentSafetyGuard.rejectReason("你好")).thenReturn(null);
        when(userProfileClient.fetchProfile(9)).thenReturn(new UserProfileDTO());
        when(aiLlmProperties.getDefaultRobotId()).thenReturn(1);
        when(aiLlmProperties.getDefaultConversationTitle()).thenReturn("默认");
        when(conversationRepository.findFirstByUserIdAndAiRobotIdAndConversationTitleOrderByUpdateTimeDesc(9, 1, "默认"))
                .thenReturn(Optional.empty());
        when(conversationRepository.save(any(AiConversation.class))).thenAnswer(invocation -> {
            AiConversation conversation = invocation.getArgument(0);
            conversation.setId(11);
            return conversation;
        });
        when(messageRepository.save(any(AiChatMessage.class))).thenAnswer(invocation -> {
            AiChatMessage message = invocation.getArgument(0);
            message.setId(21);
            return message;
        });
        when(aiService.getTrainingSummary(9)).thenReturn(new AiTrainingSummaryDTO());
        AiCompletionResult completion = new AiCompletionResult("回复", "openai", "deepseek-chat", 10, 20);
        when(aiCompletionGateway.complete(anyString(), eq("你好"))).thenReturn(completion);
        when(aiContentSafetyGuard.sanitize("回复"))
                .thenReturn(new AiContentSafetyGuard.SanitizedOutput("回复", false));

        AiChatResponseDTO response = aiChatService.chat(9, request);

        assertThat(response.getReply()).isEqualTo("回复");
        assertThat(response.getConversationId()).isEqualTo(11);
        verify(aiUsageRecorder).record(9, 11, completion);
    }

    @Test
    void usesLocalAdviceAndSkipsQuotaWhenNoProviderAvailable() {
        AiChatRequestDTO request = new AiChatRequestDTO();
        request.setMessage("怎么提高准确率");
        when(aiContentSafetyGuard.rejectReason("怎么提高准确率")).thenReturn(null);
        when(userProfileClient.fetchProfile(9)).thenReturn(new UserProfileDTO());
        when(aiLlmProperties.getDefaultRobotId()).thenReturn(1);
        when(aiLlmProperties.getDefaultConversationTitle()).thenReturn("默认");
        when(conversationRepository.findFirstByUserIdAndAiRobotIdAndConversationTitleOrderByUpdateTimeDesc(9, 1, "默认"))
                .thenReturn(Optional.empty());
        when(conversationRepository.save(any(AiConversation.class))).thenAnswer(invocation -> {
            AiConversation conversation = invocation.getArgument(0);
            conversation.setId(11);
            return conversation;
        });
        when(messageRepository.save(any(AiChatMessage.class))).thenAnswer(invocation -> {
            AiChatMessage message = invocation.getArgument(0);
            message.setId(21);
            return message;
        });
        when(aiService.getTrainingSummary(9)).thenReturn(AiTrainingSummaryDTO.builder()
                .recentAccuracy(91.2)
                .recentSpeed(150.0)
                .focusChars(List.of("k", "j"))
                .suggestedMode("dictionary")
                .build());
        when(aiCompletionGateway.complete(anyString(), eq("怎么提高准确率")))
                .thenReturn(AiCompletionResult.withoutUsage(
                        "AI 服务暂时不可用，请稍后重试。", AiCompletionResult.PROVIDER_NONE, null));
        when(aiContentSafetyGuard.sanitize(anyString()))
                .thenAnswer(invocation -> new AiContentSafetyGuard.SanitizedOutput(invocation.getArgument(0), false));

        AiChatResponseDTO response = aiChatService.chat(9, request);

        assertThat(response.getReply())
                .contains("本地建议", "平均准确率 91.2%", "建议重点练习：k、j", "「词源界定」模式")
                .doesNotContain("请稍后重试");
        // 本地建议不产生外部成本，不能占用用户 AI 配额
        verify(aiQuotaGuard, never()).recordUsage(anyInt(), anyInt(), anyInt());
        verify(aiUsageRecorder).record(eq(9), eq(11), any(AiCompletionResult.class));
    }

    @Test
    void reusesOwnedConversationAndFallsBackToDefaultSystemPrompt() {
        AiChatRequestDTO request = new AiChatRequestDTO();
        request.setMessage("你好");
        request.setConversationId(5);
        AiConversation conversation = new AiConversation();
        conversation.setId(5);
        conversation.setUserId(9);
        when(aiContentSafetyGuard.rejectReason("你好")).thenReturn(null);
        when(userProfileClient.fetchProfile(9)).thenReturn(new UserProfileDTO());
        when(conversationRepository.findById(5)).thenReturn(Optional.of(conversation));
        when(aiLlmProperties.getDefaultRobotId()).thenReturn(1);
        when(aiService.getTrainingSummary(9)).thenReturn(null);
        when(aiCompletionGateway.complete("你是打字训练助手。", "你好"))
                .thenReturn(new AiCompletionResult("回复", "openai", "deepseek-chat", 1, 2));
        when(aiContentSafetyGuard.sanitize("回复"))
                .thenReturn(new AiContentSafetyGuard.SanitizedOutput("回复", false));
        when(messageRepository.save(any(AiChatMessage.class))).thenAnswer(invocation -> {
            AiChatMessage message = invocation.getArgument(0);
            message.setId(21);
            return message;
        });

        AiChatResponseDTO response = aiChatService.chat(9, request);

        assertThat(response.getReply()).isEqualTo("回复");
        assertThat(response.getConversationId()).isEqualTo(5);
        assertThat(response.getMessageId()).isEqualTo(21);
        verify(conversationRepository).save(conversation);
    }

    @Test
    void rejectsConversationOwnedByAnotherUser() {
        AiChatRequestDTO request = new AiChatRequestDTO();
        request.setMessage("你好");
        request.setConversationId(5);
        AiConversation conversation = new AiConversation();
        conversation.setId(5);
        conversation.setUserId(8);
        when(aiContentSafetyGuard.rejectReason("你好")).thenReturn(null);
        when(userProfileClient.fetchProfile(9)).thenReturn(new UserProfileDTO());
        when(conversationRepository.findById(5)).thenReturn(Optional.of(conversation));

        AiChatResponseDTO response = aiChatService.chat(9, request);

        assertThat(response.getReply()).isEqualTo("会话不存在或无权访问。");
        assertThat(response.getConversationId()).isZero();
        verifyNoInteractions(messageRepository, aiCompletionGateway);
    }

    @Test
    void swallowsUsageRecorderFailureAndReturnsMaskedReply() {
        AiChatRequestDTO request = new AiChatRequestDTO();
        request.setMessage("你好");
        when(aiContentSafetyGuard.rejectReason("你好")).thenReturn(null);
        when(userProfileClient.fetchProfile(9)).thenReturn(new UserProfileDTO());
        when(aiLlmProperties.getDefaultRobotId()).thenReturn(1);
        when(aiLlmProperties.getDefaultConversationTitle()).thenReturn("默认");
        when(conversationRepository.findFirstByUserIdAndAiRobotIdAndConversationTitleOrderByUpdateTimeDesc(9, 1, "默认"))
                .thenReturn(Optional.empty());
        when(conversationRepository.save(any(AiConversation.class))).thenAnswer(invocation -> {
            AiConversation conversation = invocation.getArgument(0);
            conversation.setId(11);
            return conversation;
        });
        when(messageRepository.save(any(AiChatMessage.class))).thenAnswer(invocation -> {
            AiChatMessage message = invocation.getArgument(0);
            message.setId(21);
            return message;
        });
        when(aiService.getTrainingSummary(9)).thenReturn(new AiTrainingSummaryDTO());
        when(aiCompletionGateway.complete(anyString(), eq("你好")))
                .thenReturn(new AiCompletionResult("敏感回复", "openai", "deepseek-chat", 1, 2));
        when(aiContentSafetyGuard.sanitize("敏感回复"))
                .thenReturn(new AiContentSafetyGuard.SanitizedOutput("***", true));
        org.mockito.Mockito.doThrow(new IllegalStateException("usage down"))
                .when(aiUsageRecorder).record(eq(9), eq(11), any(AiCompletionResult.class));

        AiChatResponseDTO response = aiChatService.chat(9, request);

        assertThat(response.getReply()).isEqualTo("***");
    }

    @Test
    void deletesOwnedConversationAfterClearingMessages() {
        AiConversation conversation = new AiConversation();
        conversation.setId(11);
        when(conversationRepository.findByIdAndUserId(11, 9)).thenReturn(Optional.of(conversation));

        aiChatService.deleteConversation(9, 11);

        verify(messageRepository).deleteByConversation_Id(11);
        verify(conversationRepository).delete(conversation);
    }

    @Test
    void rejectsDeletingConversationOwnedByAnotherUser() {
        when(conversationRepository.findByIdAndUserId(11, 9)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> aiChatService.deleteConversation(9, 11))
                .isInstanceOf(BusinessException.class)
                .hasMessage("会话不存在或无权访问");
        verify(messageRepository, never()).deleteByConversation_Id(any());
        verify(conversationRepository, never()).delete(any(AiConversation.class));
    }
}
