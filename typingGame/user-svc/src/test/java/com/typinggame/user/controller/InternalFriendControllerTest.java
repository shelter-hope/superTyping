package com.typinggame.user.controller;

import com.typinggame.user.service.FriendMessagingGuard;
import com.typinggame.user.service.FriendService;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 内部好友接口：chat-svc 依赖其返回稳定的布尔与好友 ID 列表。
 */
class InternalFriendControllerTest {

    private final FriendMessagingGuard guard = mock(FriendMessagingGuard.class);
    private final FriendService friendService = mock(FriendService.class);
    private final InternalFriendController controller = new InternalFriendController(guard, friendService);

    @Test
    void canMessageReturnsGuardResult() {
        when(guard.canMessage(3, 5)).thenReturn(true);
        when(guard.canMessage(3, 6)).thenReturn(false);

        ResponseEntity<Map<String, Object>> allowed = controller.canMessage(3, 5);
        ResponseEntity<Map<String, Object>> denied = controller.canMessage(3, 6);

        assertEquals(true, allowed.getBody().get("allowed"));
        assertEquals(false, denied.getBody().get("allowed"));
    }

    @Test
    void friendIdsReturnsServiceList() {
        when(friendService.findFriendIds(3)).thenReturn(List.of(5, 6));

        assertEquals(List.of(5, 6), controller.friendIds(3).getBody());
    }
}
