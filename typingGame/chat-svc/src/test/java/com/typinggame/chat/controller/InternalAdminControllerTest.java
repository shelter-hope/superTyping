package com.typinggame.chat.controller;

import com.typinggame.chat.service.InternalAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 管理端内部 API：分页参数透传、发布通知的可选字段解析（空 userId 归一为 null）、删除与概览。
 */
class InternalAdminControllerTest {

    private InternalAdminService internalAdminService;
    private InternalAdminController controller;

    @BeforeEach
    void setUp() {
        internalAdminService = mock(InternalAdminService.class);
        controller = new InternalAdminController(internalAdminService);
    }

    @Test
    void queryEndpointsPassPagingAndFilters() {
        controller.conversations(2, 50, 9);
        verify(internalAdminService).getUserConversations(2, 50, 9);

        controller.messages(10, 1, 20);
        verify(internalAdminService).getFriendChatMessages(1, 20, 10);

        controller.notifications(1, 20, 9, 2, true);
        verify(internalAdminService).getSystemNotifications(1, 20, 9, 2, true);

        controller.overview();
        verify(internalAdminService).getOverview();
    }

    @Test
    void publishParsesOptionalFields() {
        when(internalAdminService.publishNotification(null, "t", "c", null)).thenReturn(3);
        Map<String, Object> body = new HashMap<>();
        body.put("userId", " ");
        body.put("title", "t");
        body.put("content", "c");

        Map<String, Object> result = controller.publish(body).getBody().getData();
        assertEquals(3, ((Number) result.get("count")).intValue());
    }

    @Test
    void publishParsesUserIdAndType() {
        when(internalAdminService.publishNotification(9, "t", "c", 2)).thenReturn(1);
        Map<String, Object> body = Map.of("userId", 9, "notificationType", 2, "title", "t", "content", "c");

        controller.publish(body);
        verify(internalAdminService).publishNotification(9, "t", "c", 2);
    }

    @Test
    void deleteNotificationDelegates() {
        controller.deleteNotification(5);
        verify(internalAdminService).deleteNotification(5);
    }
}
