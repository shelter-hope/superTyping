package com.typinggame.remote.client;

import com.typinggame.dto.audit.UserAuditEventDTO;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 审计上报客户端：空 base-url 归一化为相对内部路径；失败只告警返回 false。
 */
class UserAuditRemoteClientTest {

    private final RestTemplate restTemplate = mock(RestTemplate.class);

    @Test
    void recordsToNormalizedAuditPath() {
        UserAuditEventDTO event = new UserAuditEventDTO();
        event.setUserId(3);

        boolean blankBase = new UserAuditRemoteClient(restTemplate, "  ").record(event);
        boolean trailingSlash = new UserAuditRemoteClient(restTemplate, "http://admin-svc/").record(event);

        assertThat(blankBase).isTrue();
        assertThat(trailingSlash).isTrue();
        verify(restTemplate).postForEntity("/api/v1/internal/audit/events", event, Void.class);
        verify(restTemplate).postForEntity("http://admin-svc/api/v1/internal/audit/events", event, Void.class);
    }

    @Test
    void returnsFalseIfAuditEndpointFails() {
        when(restTemplate.postForEntity(anyString(), any(), eq(Void.class)))
                .thenThrow(new RuntimeException("audit down"));

        assertThat(new UserAuditRemoteClient(restTemplate, "http://admin-svc").record(null)).isFalse();
    }
}
