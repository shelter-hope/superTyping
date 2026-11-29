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
 * 管理端透传下游 `/api/v1/internal/admin/**`；业务 4xx 原样回传，避免统一成 500。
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
