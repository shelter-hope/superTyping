package com.typinggame.gateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 开放 API 校验客户端配置：必须产出可被 @LoadBalanced 增强的构造器。
 */
class OpenApiClientConfigTest {

    @Test
    void producesWebClientBuilder() {
        WebClient.Builder builder = new OpenApiClientConfig().openApiWebClientBuilder();

        assertNotNull(builder);
        assertNotNull(builder.build());
    }
}
