package com.typinggame.ai.service.impl;

import com.typinggame.ai.config.AiLlmConfig;
import com.typinggame.ai.entity.AiChatMessage;
import com.typinggame.ai.entity.AiConversation;
import com.typinggame.ai.repository.AiChatMessageRepository;
import com.typinggame.ai.repository.AiConversationRepository;
import com.typinggame.ai.service.AiChatService;
import com.typinggame.ai.service.AiService;
import com.typinggame.ai.support.client.LlmWorkflowClient;
import com.typinggame.ai.support.client.UserProfileClient;
import com.typinggame.dto.ai.AiChatRequestDTO;
import com.typinggame.dto.ai.AiChatResponseDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;

/**
 * AI 会话编排：落库用户/助手消息，LLM 调用委托 {@link LlmWorkflowClient}。
 */
@Slf4j
@Service
public class AiChatServiceImpl implements AiChatService {

    private static final int ROLE_USER = 1;
    private static final int ROLE_ASSISTANT = 2;
    private static final int TYPE_TEXT = 1;
    private static final int MAX_MESSAGE_LENGTH = 4000;

    private final AiConversationRepository conversationRepository;
    private final AiChatMessageRepository messageRepository;
    private final UserProfileClient userProfileClient;
    private final AiService aiService;
    private final LlmWorkflowClient llmWorkflowClient;
    private final AiLlmConfig.AiLlmProperties aiLlmProperties;

    public AiChatServiceImpl(AiConversationRepository conversationRepository,
                             AiChatMessageRepository messageRepository,
                             UserProfileClient userProfileClient,
                             AiService aiService,
                             LlmWorkflowClient llmWorkflowClient,
                             AiLlmConfig.AiLlmProperties aiLlmProperties) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.userProfileClient = userProfileClient;
        this.aiService = aiService;
        this.llmWorkflowClient = llmWorkflowClient;
        this.aiLlmProperties = aiLlmProperties;
    }

    @Override
    @Transactional
    public AiChatResponseDTO chat(Integer userId, AiChatRequestDTO request) {
        if (request == null || request.getMessage() == null || request.getMessage().isBlank()) {
            return AiChatResponseDTO.builder()
                    .reply("请输入有效内容。")
                    .conversationId(0)
                    .build();
        }
        String userMessage = request.getMessage().trim();
        if (userMessage.length() > MAX_MESSAGE_LENGTH) {
            return AiChatResponseDTO.builder()
                    .reply("输入内容不能超过" + MAX_MESSAGE_LENGTH + "个字符。")
                    .conversationId(0)
                    .build();
        }
        if (userProfileClient.fetchProfile(userId) == null) {
            return AiChatResponseDTO.builder().reply("用户不存在。").conversationId(0).build();
        }

        int robotId = aiLlmProperties.getDefaultRobotId();
        String defaultTitle = aiLlmProperties.getDefaultConversationTitle();

        AiConversation conv;
        if (request.getConversationId() != null && request.getConversationId() > 0) {
            conv = conversationRepository.findById(request.getConversationId()).orElse(null);
            if (conv == null || !conv.getUserId().equals(userId)) {
                return AiChatResponseDTO.builder().reply("会话不存在或无权访问。").conversationId(0).build();
            }
        } else {
            conv = conversationRepository
                    .findFirstByUserIdAndAiRobotIdAndConversationTitleOrderByUpdateTimeDesc(userId, robotId, defaultTitle)
                    .orElse(null);
            if (conv == null) {
                conv = new AiConversation();
                conv.setUserId(userId);
                conv.setAiRobotId(robotId);
                conv.setConversationTitle(defaultTitle);
                conv.setIsTop(false);
                conv.setIsMute(false);
                conv = conversationRepository.save(conv);
            }
        }

        Date now = new Date();

        AiChatMessage userMsg = new AiChatMessage();
        userMsg.setConversation(conv);
        userMsg.setUserId(userId);
        userMsg.setAiRobotId(robotId);
        userMsg.setMessageRole(ROLE_USER);
        userMsg.setMessageType(TYPE_TEXT);
        userMsg.setMessageContent(userMessage);
        userMsg.setSendTime(now);
        userMsg.setIsSuccess(true);
        messageRepository.save(userMsg);

        String systemPrompt = aiService.getTrainingSummary(userId).getContextForPrompt();
        if (systemPrompt == null) {
            systemPrompt = "你是打字训练助手。";
        }
        String replyContent = llmWorkflowClient.complete(systemPrompt, userMessage);

        AiChatMessage assistantMsg = new AiChatMessage();
        assistantMsg.setConversation(conv);
        assistantMsg.setUserId(userId);
        assistantMsg.setAiRobotId(robotId);
        assistantMsg.setMessageRole(ROLE_ASSISTANT);
        assistantMsg.setMessageType(TYPE_TEXT);
        assistantMsg.setMessageContent(replyContent);
        assistantMsg.setSendTime(now);
        assistantMsg.setIsSuccess(true);
        assistantMsg = messageRepository.save(assistantMsg);

        conv.setLastMessageId(assistantMsg.getId());
        conv.setLastMessageTime(now);
        conversationRepository.save(conv);

        return AiChatResponseDTO.builder()
                .reply(replyContent)
                .conversationId(conv.getId())
                .messageId(assistantMsg.getId())
                .build();
    }
}
