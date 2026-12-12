package com.typinggame.auth.support.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 账号注销远端清理：六个服务逐个调用、单点失败只记入失败清单不中断其余清理。
 */
class AccountDeletionRemoteClientTest {

    private RestTemplate restTemplate;
    private AccountDeletionRemoteClient client;

    @BeforeEach
    void setUp() {
        restTemplate = mock(RestTemplate.class);
        client = new AccountDeletionRemoteClient(restTemplate,
                "http://user-svc/user-svc", "http://game-core/game-core",
                "http://chat/chat", "http://ai/ai", "http://dict/dict", "http://admin/admin");
    }

    @Test
    void deleteRemoteDataCallsEveryServiceInOrder() {
        assertTrue(client.deleteRemoteData(7).isEmpty());

        verify(restTemplate).delete("http://game-core/game-core/api/v1/internal/accounts/7");
        verify(restTemplate).delete("http://chat/chat/api/v1/internal/accounts/7");
        verify(restTemplate).delete("http://ai/ai/api/v1/internal/accounts/7");
        verify(restTemplate).delete("http://dict/dict/api/v1/internal/accounts/7");
        verify(restTemplate).delete("http://admin/admin/api/v1/internal/accounts/7");
        verify(restTemplate).delete("http://user-svc/user-svc/api/v1/internal/users/7");
    }

    @Test
    void httpFailureIsRecordedAndRemainingServicesContinue() {
        doThrow(HttpClientErrorException.create(HttpStatus.INTERNAL_SERVER_ERROR, "boom",
                HttpHeaders.EMPTY, null, null))
                .when(restTemplate).delete("http://chat/chat/api/v1/internal/accounts/7");

        assertEquals(List.of("chat-svc"), client.deleteRemoteData(7));
        verify(restTemplate).delete("http://user-svc/user-svc/api/v1/internal/users/7");
    }

    @Test
    void runtimeFailureIsRecordedToo() {
        doThrow(new IllegalStateException("timeout")).when(restTemplate).delete(anyString());

        assertEquals(List.of("game-core-svc", "chat-svc", "ai-svc", "dict-svc", "admin-svc", "user-svc"),
                client.deleteRemoteData(7));
    }
}
