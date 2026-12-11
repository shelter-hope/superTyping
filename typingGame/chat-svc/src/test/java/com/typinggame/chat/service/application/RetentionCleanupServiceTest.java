package com.typinggame.chat.service.application;

import com.typinggame.chat.entity.ChatAttachment;
import com.typinggame.chat.repository.ChatAttachmentRepository;
import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.repository.SystemNotificationRepository;
import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.chat.support.storage.ChatFileStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RetentionCleanupServiceTest {

    private FriendChatMessageRepository messageRepository;
    private UserConversationRepository conversationRepository;
    private ChatAttachmentRepository attachmentRepository;
    private SystemNotificationRepository notificationRepository;
    private ChatFileStore fileStore;
    private RetentionCleanupService service;

    @BeforeEach
    void setUp() {
        messageRepository = mock(FriendChatMessageRepository.class);
        conversationRepository = mock(UserConversationRepository.class);
        attachmentRepository = mock(ChatAttachmentRepository.class);
        notificationRepository = mock(SystemNotificationRepository.class);
        fileStore = mock(ChatFileStore.class);
        service = new RetentionCleanupService(messageRepository, conversationRepository, attachmentRepository,
                notificationRepository, fileStore);
        ReflectionTestUtils.setField(service, "messageRetentionDays", 365L);
        ReflectionTestUtils.setField(service, "attachmentRetentionDays", 365L);
        ReflectionTestUtils.setField(service, "notificationRetentionDays", 90L);
    }

    @Test
    void dryRunCountsWithoutDeletingFilesOrRows() {
        ReflectionTestUtils.setField(service, "dryRun", true);
        when(messageRepository.countBySendTimeBefore(any())).thenReturn(10L);
        when(attachmentRepository.findByCreateTimeBefore(any())).thenReturn(List.of(attachment("a.png"), attachment("b.png")));
        when(notificationRepository.countByCreateTimeBefore(any())).thenReturn(3L);

        assertThat(service.cleanup()).isEqualTo(15L);

        verify(conversationRepository, never()).clearLastMessageRefsBefore(any());
        verify(messageRepository, never()).deleteBySendTimeBefore(any());
        verify(fileStore, never()).deleteQuietly(any());
        verify(attachmentRepository, never()).deleteByCreateTimeBefore(any());
        verify(notificationRepository, never()).deleteByCreateTimeBefore(any());
    }

    @Test
    void realRunClearsConversationRefsBeforeDeletingMessagesAndFiles() {
        ReflectionTestUtils.setField(service, "dryRun", false);
        when(attachmentRepository.findByCreateTimeBefore(any())).thenReturn(List.of(attachment("a.png"), attachment("b.png")));
        when(messageRepository.deleteBySendTimeBefore(any())).thenReturn(10);
        when(attachmentRepository.deleteByCreateTimeBefore(any())).thenReturn(2);

        assertThat(service.cleanup()).isEqualTo(12L);

        // 会话引用必须先清空，避免会话列表指向已删除消息
        InOrder order = inOrder(conversationRepository, messageRepository);
        order.verify(conversationRepository).clearLastMessageRefsBefore(any());
        order.verify(messageRepository).deleteBySendTimeBefore(any());
        verify(fileStore).deleteQuietly("a.png");
        verify(fileStore).deleteQuietly("b.png");
        verify(attachmentRepository).deleteByCreateTimeBefore(any());
        verify(notificationRepository).deleteByCreateTimeBefore(any());
    }

    private static ChatAttachment attachment(String storedName) {
        ChatAttachment attachment = new ChatAttachment();
        attachment.setStoredName(storedName);
        return attachment;
    }
}
