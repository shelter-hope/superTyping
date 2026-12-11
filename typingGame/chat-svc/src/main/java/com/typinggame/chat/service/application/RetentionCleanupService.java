package com.typinggame.chat.service.application;

import com.typinggame.chat.entity.ChatAttachment;
import com.typinggame.chat.repository.ChatAttachmentRepository;
import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.repository.SystemNotificationRepository;
import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.chat.support.storage.ChatFileStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * 聊天数据保留期清理：消息/附件默认 12 个月、通知默认 3 个月。
 * 默认 dry-run，仅打印将要清理的行数；文件删除与数据库删除一样在正式模式下才执行。
 */
@Service
public class RetentionCleanupService {

    private static final Logger log = LoggerFactory.getLogger(RetentionCleanupService.class);
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private final FriendChatMessageRepository messageRepository;
    private final UserConversationRepository conversationRepository;
    private final ChatAttachmentRepository attachmentRepository;
    private final SystemNotificationRepository notificationRepository;
    private final ChatFileStore fileStore;

    @Value("${retention.cleanup.chat-message-days:365}")
    private long messageRetentionDays;
    @Value("${retention.cleanup.chat-attachment-days:365}")
    private long attachmentRetentionDays;
    @Value("${retention.cleanup.notification-days:90}")
    private long notificationRetentionDays;
    @Value("${retention.cleanup.dry-run:true}")
    private boolean dryRun;

    public RetentionCleanupService(FriendChatMessageRepository messageRepository,
                                   UserConversationRepository conversationRepository,
                                   ChatAttachmentRepository attachmentRepository,
                                   SystemNotificationRepository notificationRepository,
                                   ChatFileStore fileStore) {
        this.messageRepository = messageRepository;
        this.conversationRepository = conversationRepository;
        this.attachmentRepository = attachmentRepository;
        this.notificationRepository = notificationRepository;
        this.fileStore = fileStore;
    }

    /** 执行一次清理；返回受影响行数合计（dry-run 时为预估行数）。 */
    @Transactional
    public long cleanup() {
        LocalDateTime now = LocalDateTime.now(ZONE);
        LocalDateTime messageCutoff = now.minusDays(messageRetentionDays);
        LocalDateTime attachmentCutoff = now.minusDays(attachmentRetentionDays);
        LocalDateTime notificationCutoff = now.minusDays(notificationRetentionDays);

        long messages = messageRepository.countBySendTimeBefore(messageCutoff);
        List<ChatAttachment> attachments = attachmentRepository.findByCreateTimeBefore(attachmentCutoff);
        long notifications = notificationRepository.countByCreateTimeBefore(notificationCutoff);
        long total = messages + attachments.size() + notifications;

        if (dryRun) {
            log.info("聊天保留期清理试运行(未删除): 消息={}, 附件={}, 通知={}", messages, attachments.size(), notifications);
            return total;
        }

        // 先清会话最近消息引用，再删消息，避免会话列表出现悬空引用
        conversationRepository.clearLastMessageRefsBefore(messageCutoff);
        int deletedMessages = messageRepository.deleteBySendTimeBefore(messageCutoff);
        for (ChatAttachment attachment : attachments) {
            fileStore.deleteQuietly(attachment.getStoredName());
        }
        int deletedAttachments = attachmentRepository.deleteByCreateTimeBefore(attachmentCutoff);
        notificationRepository.deleteByCreateTimeBefore(notificationCutoff);
        log.info("聊天保留期清理完成: 消息={}, 附件={}, 通知={}", deletedMessages, deletedAttachments, notifications);
        return (long) deletedMessages + deletedAttachments + notifications;
    }
}
