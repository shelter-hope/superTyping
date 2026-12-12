package com.typinggame.chat.support.client;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 好友鉴权客户端：仅明确 allowed=true 视为允许；无响应/缺字段由上层按拒绝处理。
 */
class UserSvcCanMessageAdapterTest {

    @Test
    void canMessageReturnsAllowedFlag() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        UserSvcCanMessageAdapter adapter = new UserSvcCanMessageAdapter(restTemplate, "http://user-svc/user-svc/");
        when(restTemplate.getForObject(anyString(), eq(Map.class), any(), any()))
                .thenReturn(Map.of("allowed", true));

        assertTrue(adapter.canMessage(1, 2));
        verify(restTemplate).getForObject(
                "http://user-svc/user-svc/api/v1/internal/friends/can-message?senderId={senderId}&receiverId={receiverId}",
                Map.class, 1, 2);
    }

    @Test
    void canMessageReturnsFalseWhenDenied() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        UserSvcCanMessageAdapter adapter = new UserSvcCanMessageAdapter(restTemplate, "http://user-svc/user-svc");
        when(restTemplate.getForObject(anyString(), eq(Map.class), any(), any()))
                .thenReturn(Map.of("allowed", false));

        assertFalse(adapter.canMessage(1, 2));
    }

    @Test
    void canMessageRejectsMissingResponseOrField() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        UserSvcCanMessageAdapter adapter = new UserSvcCanMessageAdapter(restTemplate, "http://user-svc/user-svc");
        when(restTemplate.getForObject(anyString(), eq(Map.class), any(), any())).thenReturn(null);
        assertThrows(IllegalStateException.class, () -> adapter.canMessage(1, 2));

        when(restTemplate.getForObject(anyString(), eq(Map.class), any(), any()))
                .thenReturn(Map.of("other", true));
        assertThrows(IllegalStateException.class, () -> adapter.canMessage(1, 2));
    }
}
