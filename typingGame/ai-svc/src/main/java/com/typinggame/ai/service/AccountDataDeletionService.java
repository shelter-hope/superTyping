package com.typinggame.ai.service;

import com.typinggame.ai.repository.AiChatMessageRepository;
import com.typinggame.ai.repository.AiConversationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 账号注销清理：删除 ai-svc 拥有的会话与消息。
 * 先删消息后删会话，避免外键悬挂；整体单事务、幂等。
 */
@Service
public class AccountDataDeletionService {

    private static final Logger log = LoggerFactory.getLogger(AccountDataDeletionService.class);

    private final AiChatMessageRepository messageRepository;
    private final AiConversationRepository conversationRepository;

    public AccountDataDeletionService(AiChatMessageRepository messageRepository,
                                      AiConversationRepository conversationRepository) {
        this.messageRepository = messageRepository;
        this.conversationRepository = conversationRepository;
    }

    /** 删除指定用户全部 AI 对话数据；返回是否已处理（恒 true，便于编排方统一判定）。 */
    @Transactional
    public boolean deleteUserData(Integer userId) {
        if (userId == null) {
            return false;
        }
        messageRepository.deleteByUserId(userId);
        conversationRepository.deleteByUserId(userId);
        log.info("账号注销已清理 ai 数据, userId={}", userId);
        return true;
    }
}
