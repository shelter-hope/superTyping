package com.typinggame.user.support.client;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 新用户 bootstrap 旁路：null 用户短路；基址尾斜杠归一；下游失败只告警，不让注册主流程失败。
 */
class GameCoreBootstrapClientTest {

    private final RestTemplate restTemplate = mock(RestTemplate.class);

    @Test
    void skipsNullUser() {
        GameCoreBootstrapClient client = new GameCoreBootstrapClient(restTemplate, "http://gc/game-core-svc");

        client.bootstrapUser(null);

        verifyNoInteractions(restTemplate);
    }

    @Test
    void postsToBootstrapEndpointAfterTrimmingBaseUrl() {
        GameCoreBootstrapClient client = new GameCoreBootstrapClient(restTemplate, "http://gc/game-core-svc/");

        client.bootstrapUser(7);

        verify(restTemplate).postForEntity("http://gc/game-core-svc/api/v1/internal/bootstrap-user/7",
                null, Void.class);
    }

    @Test
    void swallowsDownstreamFailure() {
        GameCoreBootstrapClient client = new GameCoreBootstrapClient(restTemplate, "http://gc/game-core-svc");
        when(restTemplate.postForEntity(anyString(), isNull(), eq(Void.class)))
                .thenThrow(new IllegalStateException("game-core down"));

        assertDoesNotThrow(() -> client.bootstrapUser(8));
        verify(restTemplate).postForEntity(anyString(), isNull(), eq(Void.class));
    }
}
