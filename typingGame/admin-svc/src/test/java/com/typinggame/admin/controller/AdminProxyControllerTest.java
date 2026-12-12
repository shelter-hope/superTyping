package com.typinggame.admin.controller;

import com.typinggame.admin.service.OperationLogService;
import com.typinggame.admin.support.client.AdminProxyClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 管理端代理：路由拼装、查询串透传、Host/Content-Length 过滤、写操作审计与状态码/响应体透传。
 */
class AdminProxyControllerTest {

    private final AdminProxyClient proxyClient = mock(AdminProxyClient.class);
    private final OperationLogService operationLogService = mock(OperationLogService.class);
    private final AdminProxyController controller = new AdminProxyController(proxyClient, operationLogService);

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @SuppressWarnings("unchecked")
    void proxiesGetWithQueryAndForwardsSafeHeadersOnly() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/admin/users");
        request.setQueryString("page=1&pageSize=20");
        request.addHeader("Host", "localhost:8080");
        request.addHeader("Content-Length", "12");
        request.addHeader("X-Trace-Id", "trace-1");
        when(proxyClient.exchange(anyString(), eq(HttpMethod.GET), any(HttpHeaders.class), anyString()))
                .thenReturn(ResponseEntity.ok("[]"));

        ResponseEntity<String> response = controller.proxy(request);

        ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<HttpHeaders> headers = ArgumentCaptor.forClass(HttpHeaders.class);
        verify(proxyClient).exchange(url.capture(), eq(HttpMethod.GET), headers.capture(), eq(""));
        assertThat(url.getValue())
                .isEqualTo("http://user-svc/user-svc/api/v1/internal/admin/users?page=1&pageSize=20");
        assertThat(headers.getValue()).doesNotContainKeys("Host", "Content-Length");
        assertThat(headers.getValue().getFirst("X-Trace-Id")).isEqualTo("trace-1");
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo("[]");
        verifyNoInteractions(operationLogService);
    }

    @Test
    @SuppressWarnings("unchecked")
    void auditsWritesWithOperatorForwardedForAndDuration() throws Exception {
        String body = "{\"status\":1}";
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/admin/users/12/status");
        request.setContent(body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        request.addHeader("X-Forwarded-For", " 1.2.3.4 , 5.6.7.8");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("42", null, List.of()));
        when(proxyClient.exchange(anyString(), eq(HttpMethod.POST), any(HttpHeaders.class), eq(body)))
                .thenReturn(ResponseEntity.status(HttpStatus.CREATED).body("{}"));

        ResponseEntity<String> response = controller.proxy(request);

        verify(operationLogService).record(eq(42), eq("POST"), eq("/api/v1/admin/users/12/status"),
                isNull(), eq(body), eq(201), eq("1.2.3.4"), anyLong());
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getHeaders().getContentType()).isEqualTo(org.springframework.http.MediaType.APPLICATION_JSON);
    }

    @Test
    @SuppressWarnings("unchecked")
    void stripsContextPathAndToleratesNonNumericOperatorOnError() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("DELETE", "/admin-svc/api/v1/admin");
        request.setContextPath("/admin-svc");
        request.setRemoteAddr("10.0.0.8");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin", null, List.of()));
        when(proxyClient.exchange(anyString(), eq(HttpMethod.DELETE), any(HttpHeaders.class), anyString()))
                .thenReturn(ResponseEntity.badRequest().body("bad"));

        ResponseEntity<String> response = controller.proxy(request);

        ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);
        verify(proxyClient).exchange(url.capture(), eq(HttpMethod.DELETE), any(HttpHeaders.class), anyString());
        assertThat(url.getValue())
                .isEqualTo("http://game-core-svc/game-core-svc/api/v1/internal/admin/");
        verify(operationLogService).record(isNull(), eq("DELETE"), eq("/api/v1/admin/"),
                isNull(), eq(""), eq(400), eq("10.0.0.8"), anyLong());
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isEqualTo("bad");
    }
}
