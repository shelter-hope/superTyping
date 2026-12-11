package com.typinggame.chat.service.application;

import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.repository.SystemNotificationRepository;
import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.chat.entity.SystemNotification;
import com.typinggame.chat.service.im.MessagePolicy;
import com.typinggame.dto.message.MessageDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * 通知中心合并列表：验证系统私信、自助表情与系统通知的合并、确定去重和倒序排序。
 */
@ExtendWith(MockitoExtension.class)
class NotificationQueryServiceTest {

    @Mock private FriendChatMessageRepository friendChatMessageRepository;
    @Mock private SystemNotificationRepository systemNotificationRepository;
    @Mock private UserConversationRepository userConversationRepository;
    @Mock private MessageDtoMapper messageDtoMapper;

    private NotificationQueryService service;

    @BeforeEach
    void setUp() {
        service = new NotificationQueryService(friendChatMessageRepository, systemNotificationRepository,
                userConversationRepository, messageDtoMapper);
    }

    @Test
    void mergesDeduplicatesAndSortsBySendTimeDesc() {
        LocalDateTime t1 = LocalDateTime.of(2026, 12, 1, 9, 0);
        LocalDateTime t2 = LocalDateTime.of(2026, 12, 2, 9, 0);
        LocalDateTime t3 = LocalDateTime.of(2026, 12, 3, 9, 0);
        FriendChatMessage duplicateA = stored(1, "c1", t1);
        FriendChatMessage duplicateB = stored(2, "c1", t1);
        FriendChatMessage emoji = stored(3, null, t2);
        when(friendChatMessageRepository.findByReceiverIdAndMessageTypeOrderBySendTimeDesc(7, MessagePolicy.TYPE_SYSTEM))
                .thenReturn(List.of(duplicateA, duplicateB));
        when(friendChatMessageRepository.findByReceiverIdAndMessageTypeOrderBySendTimeDesc(7, MessagePolicy.TYPE_EMOJI))
                .thenReturn(List.of(emoji));
        when(messageDtoMapper.toDto(duplicateA)).thenReturn(message(1, "c1", t1));
        when(messageDtoMapper.toDto(duplicateB)).thenReturn(message(2, "c1", t1));
        when(messageDtoMapper.toDto(emoji)).thenReturn(message(3, null, t2));

        SystemNotification first = notification(11, t3);
        SystemNotification repeated = notification(12, t3);
        when(systemNotificationRepository.findByUserIdOrderBySendTimeDesc(7))
                .thenReturn(List.of(first, repeated));
        when(messageDtoMapper.notificationToDto(first)).thenReturn(notificationDto(11, t3));
        when(messageDtoMapper.notificationToDto(repeated)).thenReturn(notificationDto(12, t3));

        List<MessageDTO> result = service.getSystemMessages(7);

        // 同一 clientMsgId 与同一通知内容/时刻各只保留一条，其余按发送时间倒序
        assertEquals(3, result.size());
        assertEquals(11, result.get(0).getId());
        assertEquals(3, result.get(1).getId());
        assertEquals(1, result.get(2).getId());
    }

    @Test
    void markAllNotificationsAsReadReturnsUpdatedRows() {
        when(systemNotificationRepository.markAllRead(eq(7), any(LocalDateTime.class))).thenReturn(3);

        assertEquals(3, service.markAllNotificationsAsRead(7));
    }

    private static FriendChatMessage stored(int id, String clientMsgId, LocalDateTime sendTime) {
        FriendChatMessage message = new FriendChatMessage();
        message.setId(id);
        message.setSenderId(7);
        message.setReceiverId(7);
        message.setClientMsgId(clientMsgId);
        message.setSendTime(sendTime);
        return message;
    }

    private static MessageDTO message(int id, String clientMsgId, LocalDateTime sendTime) {
        MessageDTO dto = new MessageDTO();
        dto.setId(id);
        dto.setSenderId(7);
        dto.setType("text");
        dto.setClientMsgId(clientMsgId);
        dto.setSendTime(sendTime);
        return dto;
    }

    private static SystemNotification notification(int id, LocalDateTime sendTime) {
        SystemNotification notification = new SystemNotification();
        notification.setId(id);
        notification.setUserId(7);
        notification.setNotificationType(2);
        notification.setNotificationTitle("维护公告");
        notification.setNotificationContent("今晚 22 点维护");
        notification.setIsRead(false);
        notification.setSendTime(sendTime);
        return notification;
    }

    private static MessageDTO notificationDto(int id, LocalDateTime sendTime) {
        MessageDTO dto = new MessageDTO();
        dto.setId(id);
        dto.setType(MessageDtoMapper.NOTIFICATION_TYPE);
        dto.setNotificationType(2);
        dto.setContent("维护公告：今晚 22 点维护");
        dto.setSendTime(sendTime);
        return dto;
    }
}
