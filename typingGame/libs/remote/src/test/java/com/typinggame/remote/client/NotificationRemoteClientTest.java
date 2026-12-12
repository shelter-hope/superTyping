package com.typinggame.remote.client;

import com.typinggame.dto.notification.NotificationPublishDTO;
import com.typinggame.vo.ResultMessage;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 通知发布客户端：URL 归一化 + 旁路失败只返回 false，不得抛异常阻断主流程。
 */
class NotificationRemoteClientTest {

    private final RestTemplate restTemplate = mock(RestTemplate.class);

    @Test
    void publishesToNormalizedInternalPath() {
        NotificationPublishDTO request = new NotificationPublishDTO();
        request.setUserIds(List.of(1, 2));

        boolean published = new NotificationRemoteClient(restTemplate, "http://chat-svc/").publish(request);

        assertThat(published).isTrue();
        verify(restTemplate).postForEntity(
                "http://chat-svc/api/v1/internal/notifications", request, ResultMessage.class);
    }

    @Test
    void acceptsBaseUrlThatAlreadyContainsInternalPath() {
        new NotificationRemoteClient(restTemplate, "http://chat-svc/api/v1/internal/notifications")
                .publish(new NotificationPublishDTO());

        verify(restTemplate).postForEntity(
                eq("http://chat-svc/api/v1/internal/notifications"), any(), eq(ResultMessage.class));
    }

    @Test
    void returnsFalseOnDownstreamFailureEvenForNullRequest() {
        when(restTemplate.postForEntity(anyString(), any(), eq(ResultMessage.class)))
                .thenThrow(new RuntimeException("timeout"));

        assertThat(new NotificationRemoteClient(restTemplate, "http://chat-svc").publish(null)).isFalse();
    }
}
