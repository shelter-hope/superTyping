package com.typinggame.admin.support.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * 拉取各域服务 `/internal/admin/overview/{section}`；单段失败返回 null，不拖垮整页概览。
 */
@Slf4j
@Component
public class AdminOverviewClient {
    private final RestTemplate restTemplate;

    public AdminOverviewClient(RestTemplate adminRestTemplate) {
        this.restTemplate = adminRestTemplate;
    }

    public Object fetchSection(String section, String service, String contextPath, HttpHeaders headers) {
        String url = "http://" + service + contextPath + "/api/v1/internal/admin/overview/" + section;
        try {
            ResponseEntity<Map<String, Object>> resp = restTemplate.exchange(
                    url, HttpMethod.GET, new HttpEntity<>(headers), new ParameterizedTypeReference<>() {
                    });
            Map<String, Object> body = resp.getBody();
            return body == null ? null : body.get("data");
        } catch (RuntimeException e) {
            log.warn("获取概览数据失败: {}", url, e);
            return null;
        }
    }
}
