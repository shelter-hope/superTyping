package com.typinggame.admin.support.client;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 后台代理与概览客户端：4xx 原样回传、空 body 处理、单段概览失败降级为 null。
 */
@SuppressWarnings({"unchecked", "rawtypes"})
class AdminProxyAndOverviewClientTest {

    private final RestTemplate restTemplate = mock(RestTemplate.class);

    @Test
    void proxyClientForwardsEntityAndReturnsResponse() {
        AdminProxyClient client = new AdminProxyClient(restTemplate);
        HttpHeaders headers = new HttpHeaders();
        headers.add("X-Trace-Id", "t-1");
        when(restTemplate.exchange(anyString(), eq(HttpMethod.PUT), any(HttpEntity.class), eq(String.class)))
                .thenReturn(ResponseEntity.ok("{\"ok\":true}"));

        ResponseEntity<String> response = client.exchange("http://user-svc/user-svc/x", HttpMethod.PUT, headers, "{}");

        ArgumentCaptor<HttpEntity> entity = ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).exchange(eq("http://user-svc/user-svc/x"), eq(HttpMethod.PUT), entity.capture(),
                eq(String.class));
        assertThat(entity.getValue().getBody()).isEqualTo("{}");
        assertThat(entity.getValue().getHeaders().getFirst("X-Trace-Id")).isEqualTo("t-1");
        assertThat(response.getBody()).isEqualTo("{\"ok\":true}");
    }

    @Test
    void proxyClientSendsNullBodyForBlankPayload() {
        AdminProxyClient client = new AdminProxyClient(restTemplate);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.GET), any(HttpEntity.class), eq(String.class)))
                .thenReturn(ResponseEntity.ok("[]"));

        client.exchange("http://x", HttpMethod.GET, new HttpHeaders(), "");

        ArgumentCaptor<HttpEntity> entity = ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).exchange(anyString(), eq(HttpMethod.GET), entity.capture(), eq(String.class));
        assertThat(entity.getValue().getBody()).isNull();
    }

    @Test
    void proxyClientPassesThroughDownstreamClientErrors() {
        AdminProxyClient client = new AdminProxyClient(restTemplate);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.DELETE), any(HttpEntity.class), eq(String.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.CONFLICT, "conflict",
                        HttpHeaders.EMPTY, "{\"code\":409}".getBytes(StandardCharsets.UTF_8),
                        StandardCharsets.UTF_8));

        ResponseEntity<String> response = client.exchange("http://x", HttpMethod.DELETE, new HttpHeaders(), null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isEqualTo("{\"code\":409}");
    }

    @Test
    void overviewClientExtractsDataSection() {
        AdminOverviewClient client = new AdminOverviewClient(restTemplate);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.GET), any(HttpEntity.class),
                org.mockito.ArgumentMatchers.<ParameterizedTypeReference<Map<String, Object>>>any()))
                .thenReturn(ResponseEntity.ok(Map.of("data", List.of(1, 2))));

        Object data = client.fetchSection("users", "user-svc", "/user-svc", new HttpHeaders());

        assertThat(data).isEqualTo(List.of(1, 2));
        verify(restTemplate).exchange(eq("http://user-svc/user-svc/api/v1/internal/admin/overview/users"),
                eq(HttpMethod.GET), any(HttpEntity.class),
                org.mockito.ArgumentMatchers.<ParameterizedTypeReference<Map<String, Object>>>any());
    }

    @Test
    void overviewClientReturnsNullForEmptyBodyOrFailure() {
        AdminOverviewClient client = new AdminOverviewClient(restTemplate);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.GET), any(HttpEntity.class),
                org.mockito.ArgumentMatchers.<ParameterizedTypeReference<Map<String, Object>>>any()))
                .thenReturn(ResponseEntity.ok(null))
                .thenThrow(new RuntimeException("down"));

        assertThat(client.fetchSection("users", "user-svc", "/user-svc", new HttpHeaders())).isNull();
        assertThat(client.fetchSection("users", "user-svc", "/user-svc", new HttpHeaders())).isNull();
    }
}
