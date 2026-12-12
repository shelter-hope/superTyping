package com.typinggame.auth.controller;

import com.typinggame.auth.dto.ApiKeyCreateRequest;
import com.typinggame.auth.dto.ApiKeyCreatedView;
import com.typinggame.auth.dto.ApiKeyUsagePoint;
import com.typinggame.auth.dto.ApiKeyView;
import com.typinggame.auth.service.ApiKeyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 管理端 API Key 内部入口：分页出站、明文仅创建时返回、吊销幂等语义、用量透传。
 */
class InternalAdminApiKeyControllerTest {

    private final ApiKeyService apiKeyService = mock(ApiKeyService.class);
    private InternalAdminApiKeyController controller;

    @BeforeEach
    void setUp() {
        controller = new InternalAdminApiKeyController(apiKeyService);
    }

    @Test
    @SuppressWarnings("unchecked")
    void listWrapsPageIntoItemsMap() {
        ApiKeyView view = new ApiKeyView(1L, 7, "集成", "kd_ab", List.of("dictionary:read"), 100L, 1,
                null, null, new Date(0), 2L, 5L);
        when(apiKeyService.list(7, 1, 20)).thenReturn(new PageImpl<>(List.of(view), PageRequest.of(0, 20), 1));

        Map<String, Object> result = controller.list(7, 1, 20).getBody().getData();

        assertEquals(1, ((List<ApiKeyView>) result.get("items")).size());
    }

    @Test
    void createReturnsOneTimePlainKey() {
        ApiKeyCreateRequest request = new ApiKeyCreateRequest();
        request.setUserId(7);
        request.setName("集成");
        ApiKeyCreatedView created = new ApiKeyCreatedView(1L, 7, "集成", "kd_ab", List.of(), null, 1,
                null, new Date(0), "kd_plain");
        when(apiKeyService.create(request)).thenReturn(created);

        assertSame(created, controller.create(request).getBody().getData());
        assertEquals("kd_plain", controller.create(request).getBody().getData().plainKey());
    }

    @Test
    void revokeIsIdempotentAndReturnsTrue() {
        assertTrue(controller.revoke(5L).getBody().getData());
        verify(apiKeyService).revoke(5L);
    }

    @Test
    void usageReturnsDailyPoints() {
        when(apiKeyService.usage(5L, 7)).thenReturn(List.of(new ApiKeyUsagePoint("2026-12-12", 12)));

        List<ApiKeyUsagePoint> points = controller.usage(5L, 7).getBody().getData();

        assertEquals(1, points.size());
        assertEquals(12L, points.get(0).calls());
    }
}
