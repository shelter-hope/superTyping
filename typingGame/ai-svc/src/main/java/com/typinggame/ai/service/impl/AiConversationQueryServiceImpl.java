package com.typinggame.ai.service.impl;

import com.typinggame.ai.dto.AiChatMessageItemDTO;
import com.typinggame.ai.dto.AiChatMessagePageDTO;
import com.typinggame.ai.dto.AiConversationItemDTO;
import com.typinggame.ai.dto.AiConversationPageDTO;
import com.typinggame.ai.entity.AiChatMessage;
import com.typinggame.ai.entity.AiConversation;
import com.typinggame.ai.repository.AiChatMessageRepository;
import com.typinggame.ai.repository.AiConversationRepository;
import com.typinggame.ai.service.AiConversationQueryService;
import com.typinggame.common.exception.BusinessException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * AI 会话查询服务实现：分页边界收敛在服务层（page≥1、1≤pageSize≤100），
 * 读操作不涉及跨表写，事务只读标记以提示驱动优化。
 */
@Service
@Transactional(readOnly = true)
public class AiConversationQueryServiceImpl implements AiConversationQueryService {

    /** 分页硬上限：防止无界查询拖垮列表接口（规则：分页必须有边界）。 */
    private static final int MAX_PAGE_SIZE = 100;

    @Autowired
    private AiConversationRepository aiConversationRepository;
    @Autowired
    private AiChatMessageRepository aiChatMessageRepository;

    @Override
    public AiConversationPageDTO listConversations(Integer userId, int page, int pageSize) {
        Pageable pageable = checkedPageable(page, pageSize);
        Page<AiConversation> result = aiConversationRepository.findByUserIdOrderByIsTopDescLastMessageTimeDesc(userId, pageable);
        List<AiConversationItemDTO> items = result.getContent().stream()
                .map(conversation -> AiConversationItemDTO.builder()
                        .conversationId(conversation.getId())
                        .title(conversation.getConversationTitle())
                        .aiRobotId(conversation.getAiRobotId())
                        .lastMessageTime(conversation.getLastMessageTime())
                        .isTop(conversation.getIsTop())
                        .build())
                .toList();
        return AiConversationPageDTO.builder()
                .items(items)
                .total(result.getTotalElements())
                .page(page)
                .pageSize(pageSize)
                .build();
    }

    @Override
    public AiChatMessagePageDTO listMessages(Integer userId, Integer conversationId, int page, int pageSize) {
        // 归属校验先行：他人会话与不存在会话返回同一 404 语义，不泄露会话存在性
        aiConversationRepository.findByIdAndUserId(conversationId, userId)
                .orElseThrow(() -> BusinessException.notFound("会话不存在"));
        Pageable pageable = checkedPageable(page, pageSize);
        Page<AiChatMessage> result = aiChatMessageRepository.findPageByConversation_IdOrderBySendTimeDesc(conversationId, pageable);
        List<AiChatMessageItemDTO> items = result.getContent().stream()
                .map(message -> AiChatMessageItemDTO.builder()
                        .messageId(message.getId())
                        .messageRole(message.getMessageRole())
                        .content(message.getMessageContent())
                        .sendTime(message.getSendTime())
                        .success(message.getIsSuccess())
                        .build())
                .toList();
        return AiChatMessagePageDTO.builder()
                .items(items)
                .total(result.getTotalElements())
                .page(page)
                .pageSize(pageSize)
                .build();
    }

    /** 分页参数统一防御：非法值直接 400（参数错误语义），拒绝静默修正掩盖前端缺陷。 */
    private Pageable checkedPageable(int page, int pageSize) {
        if (page < 1) {
            throw BusinessException.badRequest("page 必须从 1 开始");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw BusinessException.badRequest("pageSize 必须在 1-" + MAX_PAGE_SIZE + " 之间");
        }
        return PageRequest.of(page - 1, pageSize);
    }
}
