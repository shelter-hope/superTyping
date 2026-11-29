package com.typinggame.admin.support.client;

import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

/**
 * 按 AdminRoutes 透传到 user/game-core/chat/dict/ai/lab 等服务的 `/api/v1/internal/admin/**`。
 * 失败策略：下游业务 4xx 原样回传（不升成 500）；连接类异常由调用方/全局处理。
 */
@Component
public class AdminProxyClient {
    private final RestTemplate restTemplate;

    public AdminProxyClient(RestTemplate adminRestTemplate) {
        this.restTemplate = adminRestTemplate;
    }

    public ResponseEntity<String> exchange(String url, HttpMethod method, HttpHeaders headers, String body) {
        try {
            return restTemplate.exchange(
                    url, method, new HttpEntity<>(body == null || body.isEmpty() ? null : body, headers), String.class);
        } catch (HttpStatusCodeException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(e.getResponseBodyAsString());
        }
    }
}
