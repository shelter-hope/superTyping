package com.typinggame.auth.controller;

import com.typinggame.auth.service.ApiKeyService;
import com.typinggame.dto.apikey.ApiKeyValidationRequest;
import com.typinggame.dto.apikey.ApiKeyValidationResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 开放 API Key 校验入口：空请求按无效处理（不抛 4xx），有效请求透传校验结果。
 */
class InternalApiKeyControllerTest {

    private final ApiKeyService apiKeyService = mock(ApiKeyService.class);
    private InternalApiKeyController controller;

    @BeforeEach
    void setUp() {
        controller = new InternalApiKeyController(apiKeyService);
    }

    @Test
    void nullRequestIsInvalidWithoutServiceCall() {
        ApiKeyValidationResponse response = controller.validate(null).getBody().getData();

        assertFalse(response.valid());
        assertNull(response.keyId());
        assertTrue(response.scopes().isEmpty());
        verifyNoInteractions(apiKeyService);
    }

    @Test
    void validRequestDelegatesToService() {
        ApiKeyValidationRequest request = new ApiKeyValidationRequest("kd_plain");
        ApiKeyValidationResponse expected = new ApiKeyValidationResponse(true, 1L, 7,
                List.of("dictionary:read"), false);
        when(apiKeyService.validate("kd_plain")).thenReturn(expected);

        ApiKeyValidationResponse response = controller.validate(request).getBody().getData();

        assertEquals(expected, response);
        assertEquals(7, response.userId());
        verify(apiKeyService).validate("kd_plain");
    }
}
