package com.typinggame.auth.controller;

import com.typinggame.auth.service.ApiKeyService;
import com.typinggame.dto.apikey.ApiKeyValidationRequest;
import com.typinggame.dto.apikey.ApiKeyValidationResponse;
import com.typinggame.vo.ResultMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 开放读 API 密钥校验（集群内部，网关调用）：POST /api/v1/internal/api-keys/validate。
 *
 * <p>网关对含 /internal/ 的外部路径统一 404，因此本接口只在集群内可达；
 * 无效密钥返回 data.valid=false 而不是 4xx，由网关统一转成对外 401。
 */
@RestController
@RequestMapping("/api/v1/internal/api-keys")
public class InternalApiKeyController {

    private final ApiKeyService apiKeyService;

    public InternalApiKeyController(ApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @PostMapping("/validate")
    public ResponseEntity<ResultMessage<ApiKeyValidationResponse>> validate(
            @RequestBody(required = false) ApiKeyValidationRequest request) {
        ApiKeyValidationResponse response = request == null
                ? ApiKeyValidationResponse.invalid()
                : apiKeyService.validate(request.key());
        return ResponseEntity.ok(ResultMessage.success(response));
    }
}
