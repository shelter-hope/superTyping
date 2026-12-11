package com.typinggame.ai.service;

import com.typinggame.ai.repository.AiChatMessageRepository;
import com.typinggame.ai.repository.AiConversationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

/**
 * AI 对话保留期清理：默认 6 个月，按会话最后活动时间判定。
 * 默认 dry-run，仅打印影响行数；正式模式先删消息再删会话。
 */
@Service
public class RetentionCleanupService {

    private static final Logger log = LoggerFactory.getLogger(RetentionCleanupService.class);
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private final AiChatMessageRepository messageRepository;
    private final AiConversationRepository conversationRepository;

    @Value("${retention.cleanup.ai-conversation-days:180}")
    private long conversationRetentionDays;
    @Value("${retention.cleanup.dry-run:true}")
    private boolean dryRun;

    public RetentionCleanupService(AiChatMessageRepository messageRepository,
                                   AiConversationRepository conversationRepository) {
        this.messageRepository = messageRepository;
        this.conversationRepository = conversationRepository;
    }

    /** 执行一次清理；返回受影响行数合计（dry-run 时为预估行数）。 */
    @Transactional
    public long cleanup() {
        Date cutoff = Date.from(LocalDateTime.now(ZONE).minusDays(conversationRetentionDays)
                .atZone(ZONE).toInstant());
        long messages = messageRepository.countByConversation_UpdateTimeBefore(cutoff);
        long conversations = conversationRepository.countByUpdateTimeBefore(cutoff);

        if (dryRun) {
            log.info("AI 保留期清理试运行(未删除): 消息={}, 会话={}", messages, conversations);
            return messages + conversations;
        }

        int deletedMessages = messageRepository.deleteByConversationUpdateTimeBefore(cutoff);
        int deletedConversations = conversationRepository.deleteByUpdateTimeBefore(cutoff);
        log.info("AI 保留期清理完成: 消息={}, 会话={}", deletedMessages, deletedConversations);
        return (long) deletedMessages + deletedConversations;
    }
}
