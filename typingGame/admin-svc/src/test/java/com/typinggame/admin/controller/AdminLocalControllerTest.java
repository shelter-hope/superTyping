package com.typinggame.admin.controller;

import com.typinggame.admin.service.OperationLogService;
import com.typinggame.admin.support.client.AdminOverviewClient;
import com.typinggame.vo.ResultMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * admin-svc 本地接口：概览按段容错聚合、透传调用方令牌，操作日志直读审计表。
 */
class AdminLocalControllerTest {

    private final AdminOverviewClient overviewClient = mock(AdminOverviewClient.class);
    private final OperationLogService operationLogService = mock(OperationLogService.class);
    private final AdminLocalController controller =
            new AdminLocalController(overviewClient, operationLogService);

    @Test
    void overviewForwardsAuthorizationAndToleratesMissingSections() {
        when(overviewClient.fetchSection(anyString(), anyString(), anyString(), any(HttpHeaders.class)))
                .thenReturn(null);
        when(overviewClient.fetchSection(eq("users"), anyString(), anyString(), any(HttpHeaders.class)))
                .thenReturn(Map.of("total", 3));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer token");

        ResponseEntity<ResultMessage<Map<String, Object>>> response = controller.overview(request);

        assertEquals(Map.of("total", 3), response.getBody().getData().get("users"));
        assertTrue(response.getBody().getData().containsKey("chat"));
        ArgumentCaptor<HttpHeaders> headers = ArgumentCaptor.forClass(HttpHeaders.class);
        verify(overviewClient, org.mockito.Mockito.atLeastOnce())
                .fetchSection(anyString(), anyString(), anyString(), headers.capture());
        assertEquals("Bearer token", headers.getValue().getFirst(HttpHeaders.AUTHORIZATION));
    }

    @Test
    void overviewWithoutAuthorizationSendsNoHeader() {
        when(overviewClient.fetchSection(anyString(), anyString(), anyString(), any(HttpHeaders.class)))
                .thenReturn(null);

        controller.overview(new MockHttpServletRequest());

        ArgumentCaptor<HttpHeaders> headers = ArgumentCaptor.forClass(HttpHeaders.class);
        verify(overviewClient, org.mockito.Mockito.atLeastOnce())
                .fetchSection(anyString(), anyString(), anyString(), headers.capture());
        assertFalse(headers.getValue().containsKey(HttpHeaders.AUTHORIZATION));
    }

    @Test
    void operationLogsDelegateFilters() {
        Map<String, Object> page = Map.of("items", java.util.List.of(), "total", 0);
        when(operationLogService.list(1, 20, 7, "GET", "/x", true)).thenReturn(page);

        assertEquals(page, controller.operationLogs(1, 20, 7, "GET", "/x", true).getBody().getData());
    }
}
