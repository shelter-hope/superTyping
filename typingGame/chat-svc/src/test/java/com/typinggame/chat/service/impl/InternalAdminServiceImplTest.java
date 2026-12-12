package com.typinggame.chat.service.impl;

import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.repository.SystemNotificationRepository;
import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.chat.service.notification.NotificationService;
import com.typinggame.chat.support.client.UserProfileClient;
import com.typinggame.common.admin.AdminFilter;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.enums.NotificationType;
import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.chat.entity.SystemNotification;
import com.typinggame.chat.entity.UserConversation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InternalAdminServiceImplTest {

    private UserConversationRepository conversationRepository;
    private FriendChatMessageRepository messageRepository;
    private SystemNotificationRepository notificationRepository;
    private UserProfileClient userProfileClient;
    private InternalAdminServiceImpl service;

    @BeforeEach
    void setUp() {
        conversationRepository = mock(UserConversationRepository.class);
        messageRepository = mock(FriendChatMessageRepository.class);
        notificationRepository = mock(SystemNotificationRepository.class);
        userProfileClient = mock(UserProfileClient.class);
        NotificationService notificationService = new NotificationService(notificationRepository, userProfileClient);
        service = new InternalAdminServiceImpl(conversationRepository, messageRepository,
                notificationRepository, notificationService);
    }

    @SuppressWarnings("unchecked")
    private List<SystemNotification> savedRows() {
        ArgumentCaptor<List<SystemNotification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());
        return captor.getValue();
    }

    @Test
    void broadcastCreatesOneUnreadRowPerUser() {
        when(userProfileClient.allUserIds()).thenReturn(List.of(1, 2, 3));

        int count = service.publishNotification(null, " 维护通知 ", "今晚 22 点维护", null);

        assertEquals(3, count);
        List<SystemNotification> rows = savedRows();
        assertEquals(List.of(1, 2, 3), rows.stream().map(SystemNotification::getUserId).toList());
        rows.forEach(n -> {
            assertEquals("维护通知", n.getNotificationTitle());
            assertEquals(NotificationType.SYSTEM_ANNOUNCEMENT.getCode(), n.getNotificationType());
            assertFalse(n.getIsRead());
        });
    }

    @Test
    void targetedNotificationRequiresExistingUser() {
        when(userProfileClient.exists(42)).thenReturn(false);

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.publishNotification(42, "t", "c", 1));

        assertEquals(404, e.getCode());
        verify(notificationRepository, never()).saveAll(any());
    }

    @Test
    void rejectsBlankTitle() {
        assertThrows(BusinessException.class, () -> service.publishNotification(null, " ", "c", null));
        verify(notificationRepository, never()).saveAll(any());
    }

    @Test
    void conversationQueryClampsPageAndReturnsItems() {
        UserConversation conversation = new UserConversation();
        conversation.setId(1);
        when(conversationRepository.findAll(any(AdminFilter.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(conversation)));

        Map<String, Object> result = service.getUserConversations(0, 500, 3);

        List<?> items = (List<?>) result.get("items");
        assertEquals(1, items.size());
        assertEquals(1, ((Map<?, ?>) items.get(0)).get("id"));
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(conversationRepository).findAll(any(AdminFilter.class), pageable.capture());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(200, pageable.getValue().getPageSize());
    }

    @Test
    void messageAndNotificationQueriesUseRequestedPage() {
        when(messageRepository.findAll(any(AdminFilter.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(new FriendChatMessage())));
        when(notificationRepository.findAll(any(AdminFilter.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(new SystemNotification())));

        assertTrue(service.getFriendChatMessages(2, 10, 8).containsKey("items"));
        assertTrue(service.getSystemNotifications(1, 20, 7, 1, false).containsKey("items"));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(messageRepository).findAll(any(AdminFilter.class), pageable.capture());
        assertEquals(1, pageable.getValue().getPageNumber());
        assertEquals(10, pageable.getValue().getPageSize());
    }

    @Test
    void deleteNotificationChecksExistence() {
        when(notificationRepository.existsById(1)).thenReturn(false);
        assertEquals(404, assertThrows(BusinessException.class,
                () -> service.deleteNotification(1)).getCode());
        verify(notificationRepository, never()).deleteById(1);

        when(notificationRepository.existsById(2)).thenReturn(true);
        service.deleteNotification(2);
        verify(notificationRepository).deleteById(2);
    }

    @Test
    void overviewAggregatesTotalsAndTodayMessages() {
        when(messageRepository.count()).thenReturn(100L);
        when(messageRepository.count(any(AdminFilter.class))).thenReturn(5L);
        when(notificationRepository.count()).thenReturn(7L);

        Map<String, Object> overview = service.getOverview();

        assertEquals(100L, ((Number) overview.get("messageCount")).longValue());
        assertEquals(5L, ((Number) overview.get("messagesToday")).longValue());
        assertEquals(7L, ((Number) overview.get("notificationCount")).longValue());
    }
}
