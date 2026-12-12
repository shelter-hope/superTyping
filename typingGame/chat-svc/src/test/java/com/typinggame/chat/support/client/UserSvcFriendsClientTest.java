package com.typinggame.chat.support.client;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 好友 ID 查询客户端：URL 归一化与失败降级为空列表（不阻断 IM）。
 */
class UserSvcFriendsClientTest {

    @Test
    void findFriendIdsReturnsPayload() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        UserSvcFriendsClient client = new UserSvcFriendsClient(restTemplate, "http://user-svc/user-svc/");
        when(restTemplate.getForObject(anyString(), eq(Integer[].class), any(Object.class)))
                .thenReturn(new Integer[]{1, 2});

        assertEquals(List.of(1, 2), client.findFriendIds(7));
        verify(restTemplate).getForObject(
                "http://user-svc/user-svc/api/v1/internal/friends/ids?userId={userId}",
                Integer[].class, 7);
    }

    @Test
    void findFriendIdsTreatsNullAsEmpty() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        UserSvcFriendsClient client = new UserSvcFriendsClient(restTemplate, "http://user-svc/user-svc");
        when(restTemplate.getForObject(anyString(), eq(Integer[].class), any(Object.class))).thenReturn(null);

        assertTrue(client.findFriendIds(7).isEmpty());
    }

    @Test
    void findFriendIdsFailsOpen() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        UserSvcFriendsClient client = new UserSvcFriendsClient(restTemplate, "http://user-svc/user-svc");
        when(restTemplate.getForObject(anyString(), eq(Integer[].class), any(Object.class)))
                .thenThrow(new IllegalStateException("down"));

        assertTrue(client.findFriendIds(7).isEmpty());
    }
}
