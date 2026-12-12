package com.typinggame.chat.service.notification;

import com.typinggame.chat.entity.SystemNotification;
import com.typinggame.chat.repository.SystemNotificationRepository;
import com.typinggame.chat.support.client.UserProfileClient;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.notification.NotificationPublishDTO;
import com.typinggame.enums.NotificationType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 通知平台模块发布契约：类型归一、接收人边界与业务字段落库。
 */
class NotificationServiceTest {

    private SystemNotificationRepository repository;
    private NotificationService service;

    @BeforeEach
    void setUp() {
        repository = mock(SystemNotificationRepository.class);
        service = new NotificationService(repository, mock(UserProfileClient.class));
    }

    @Test
    void defaultsToAnnouncementAndPersistsBusinessFields() {
        LocalDateTime expireTime = LocalDateTime.now().plusDays(1);
        NotificationPublishDTO request = request(List.of(7, 8), " 维护通知 ", "今晚 22 点维护");
        request.setBusinessId(99);
        request.setExpireTime(expireTime);

        int count = service.publishToUsers(request);

        assertEquals(2, count);
        ArgumentCaptor<List<SystemNotification>> captor = captor();
        List<SystemNotification> rows = captor.getValue();
        assertEquals(List.of(7, 8), rows.stream().map(SystemNotification::getUserId).toList());
        rows.forEach(row -> {
            assertEquals(NotificationType.SYSTEM_ANNOUNCEMENT.getCode(), row.getNotificationType());
            assertEquals("维护通知", row.getNotificationTitle());
            assertEquals(99, row.getBusinessId());
            assertEquals(expireTime, row.getExpireTime());
            assertFalse(row.getIsRead());
        });
    }

    @Test
    void rejectsEmptyReceivers() {
        NotificationPublishDTO request = request(List.of(), "t", "c");

        BusinessException error = assertThrows(BusinessException.class, () -> service.publishToUsers(request));

        assertEquals(400, error.getCode());
        verify(repository, never()).saveAll(any());
    }

    @Test
    void rejectsUnknownNotificationType() {
        NotificationPublishDTO request = request(List.of(1), "t", "c");
        request.setNotificationType(99);

        BusinessException error = assertThrows(BusinessException.class, () -> service.publishToUsers(request));

        assertEquals(400, error.getCode());
        verify(repository, never()).saveAll(any());
    }

    @Test
    void rejectsTooManyReceivers() {
        List<Integer> receivers = IntStream.rangeClosed(1, NotificationService.MAX_RECEIVERS + 1).boxed().toList();

        assertThrows(BusinessException.class,
                () -> service.publishToUsers(request(receivers, "t", "c")));
        verify(repository, never()).saveAll(any());
    }

    private static NotificationPublishDTO request(List<Integer> userIds, String title, String content) {
        NotificationPublishDTO request = new NotificationPublishDTO();
        request.setUserIds(userIds);
        request.setTitle(title);
        request.setContent(content);
        return request;
    }

    @SuppressWarnings("unchecked")
    private ArgumentCaptor<List<SystemNotification>> captor() {
        ArgumentCaptor<List<SystemNotification>> captor = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(captor.capture());
        return captor;
    }
}
