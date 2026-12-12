package com.typinggame.ai.service.impl;

import com.typinggame.ai.config.AiLlmConfig;
import com.typinggame.ai.entity.AiChatMessage;
import com.typinggame.ai.entity.AiConversation;
import com.typinggame.ai.repository.AiChatMessageRepository;
import com.typinggame.ai.repository.AiConversationRepository;
import com.typinggame.ai.service.AiChatService;
import com.typinggame.ai.service.AiService;
import com.typinggame.ai.support.ai.AiCompletionGateway;
import com.typinggame.ai.support.ai.AiCompletionResult;
import com.typinggame.ai.support.ai.LocalTrainingAdvice;
import com.typinggame.ai.support.client.UserProfileClient;
import com.typinggame.ai.support.quota.AiQuotaGuard;
import com.typinggame.ai.support.safety.AiContentSafetyGuard;
import com.typinggame.ai.support.usage.AiUsageRecorder;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.ai.AiChatRequestDTO;
import com.typinggame.dto.ai.AiChatResponseDTO;
import com.typinggame.dto.ai.AiTrainingSummaryDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;

/**
 * AI 会话编排：落库用户/助手消息，LLM 调用委托 {@link AiCompletionGateway}，
 * 由网关按配置选择供应商并在失败时降级；无供应商承接时改用 {@link LocalTrainingAdvice} 的本地建议，
 * 本类不感知具体供应商协议。
 */
@Slf4j
@Service
public class AiChatServiceImpl implements AiChatService {

    private static final int ROLE_USER = 1;
    private static final int ROLE_ASSISTANT = 2;
    private static final int TYPE_TEXT = 1;

    private final AiConversationRepository conversationRepository;
    private final AiChatMessageRepository messageRepository;
    private final UserProfileClient userProfileClient;
    private final AiService aiService;
    private final AiCompletionGateway aiCompletionGateway;
    private final AiLlmConfig.AiLlmProperties aiLlmProperties;
    private final AiQuotaGuard aiQuotaGuard;
    private final AiContentSafetyGuard aiContentSafetyGuard;
    private final AiUsageRecorder aiUsageRecorder;

    public AiChatServiceImpl(AiConversationRepository conversationRepository,
                             AiChatMessageRepository messageRepository,
                             UserProfileClient userProfileClient,
                             AiService aiService,
                             AiCompletionGateway aiCompletionGateway,
                             AiLlmConfig.AiLlmProperties aiLlmProperties,
                             AiQuotaGuard aiQuotaGuard,
                             AiContentSafetyGuard aiContentSafetyGuard,
                             AiUsageRecorder aiUsageRecorder) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.userProfileClient = userProfileClient;
        this.aiService = aiService;
        this.aiCompletionGateway = aiCompletionGateway;
        this.aiLlmProperties = aiLlmProperties;
        this.aiQuotaGuard = aiQuotaGuard;
        this.aiContentSafetyGuard = aiContentSafetyGuard;
        this.aiUsageRecorder = aiUsageRecorder;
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
        // 内容安全前置：超长或命中违禁词直接拒绝，不消耗配额、不落库
        String rejection = aiContentSafetyGuard.rejectReason(userMessage);
        if (rejection != null) {
            return AiChatResponseDTO.builder().reply(rejection).conversationId(0).build();
        }
        if (userProfileClient.fetchProfile(userId) == null) {
            return AiChatResponseDTO.builder().reply("用户不存在。").conversationId(0).build();
        }
        // 配额在调用供应商前预检，超限直接 429；Redis 故障由 Guard 放行
        aiQuotaGuard.ensureWithinQuota(userId, userMessage.length());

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

        AiTrainingSummaryDTO summary = aiService.getTrainingSummary(userId);
        String systemPrompt = summary == null ? null : summary.getContextForPrompt();
        if (systemPrompt == null) {
            systemPrompt = "你是打字训练助手。";
        }
        AiCompletionResult completion = aiCompletionGateway.complete(systemPrompt, userMessage);
        // 无供应商承接时改用本地规则建议：不把统一降级文案当作可用回答，也不虚构摘要中没有的数据
        String replyContent = completion.served()
                ? completion.content()
                : LocalTrainingAdvice.compose(summary);
        // 输出脱敏：命中违禁词替换为掩码；只记录命中事实与用户/会话标识，不记录原文
        AiContentSafetyGuard.SanitizedOutput sanitized = aiContentSafetyGuard.sanitize(replyContent);
        if (sanitized.masked()) {
            log.warn("AI 回复命中敏感词已脱敏: userId={}, conversationId={}", userId, conv.getId());
        }
        replyContent = sanitized.content();
        // 只有真实供应商承接才计入配额；本地建议不产生外部成本，也不占用用户额度
        if (completion.served()) {
            aiQuotaGuard.recordUsage(userId, userMessage.length(), replyContent == null ? 0 : replyContent.length());
        }
        // 成本埋点为旁路：独立事务写入，失败只告警，不能影响已生成的回复与本局会话落库
        try {
            aiUsageRecorder.record(userId, conv.getId(), completion);
        } catch (Exception exception) {
            log.warn("AI 用量埋点写入失败，忽略本次记录: userId={}, provider={}, error={}",
                    userId, completion.provider(), exception.toString());
        }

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

    @Override
    @Transactional
    public void deleteConversation(Integer userId, Integer conversationId) {
        AiConversation conversation = conversationRepository.findByIdAndUserId(conversationId, userId)
                .orElseThrow(() -> BusinessException.notFound("会话不存在或无权访问"));
        // 先删消息再删会话：不依赖数据库级联，便于不同环境保持一致行为
        messageRepository.deleteByConversation_Id(conversationId);
        conversationRepository.delete(conversation);
    }
}
