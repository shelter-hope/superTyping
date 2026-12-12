package com.typinggame.chat.controller;

import com.typinggame.chat.service.application.AccountDataDeletionService;
import com.typinggame.chat.service.notification.NotificationService;
import com.typinggame.dto.notification.NotificationPublishDTO;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 服务间入口：通知发布返回写入条数，账号数据清理返回删除结果。
 */
class InternalNotificationAndAccountControllerTest {

    @Test
    void publishReturnsWrittenCount() {
        NotificationService notificationService = mock(NotificationService.class);
        InternalNotificationController controller = new InternalNotificationController(notificationService);
        NotificationPublishDTO request = new NotificationPublishDTO();
        when(notificationService.publishToUsers(request)).thenReturn(2);

        Map<String, Object> body = controller.publish(request).getBody().getData();

        assertEquals(2, ((Number) body.get("count")).intValue());
    }

    @Test
    void deleteAccountDataDelegates() {
        AccountDataDeletionService deletionService = mock(AccountDataDeletionService.class);
        InternalAccountController controller = new InternalAccountController(deletionService);
        when(deletionService.deleteUserData(7)).thenReturn(true);

        assertTrue(controller.deleteAccountData(7).getBody().getData());
        verify(deletionService).deleteUserData(7);
    }
}
