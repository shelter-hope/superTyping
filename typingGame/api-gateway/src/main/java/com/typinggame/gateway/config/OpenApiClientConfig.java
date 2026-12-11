package com.typinggame.gateway.config;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * 开放读 API Key 校验用的负载均衡 WebClient：
 * 通过 {@code lb://auth-svc} 走 Nacos 服务发现，避免写死实例地址。
 */
@Configuration
public class OpenApiClientConfig {

    @Bean
    @LoadBalanced
    public WebClient.Builder openApiWebClientBuilder() {
        return WebClient.builder();
    }
}
