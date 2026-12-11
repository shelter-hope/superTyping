package com.typinggame.auth.config;

import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

/**
 * auth-svc 出站 HTTP 客户端配置：为 UserProfileClient 提供 authRestTemplate。
 * 显式超时（连接 2s / 读取 3s），防止 user-svc 抖动拖垮登录主流程。
 */
@Configuration
public class AuthClientConfig {

    @Bean
    public RestTemplate authRestTemplate(RestTemplateBuilder builder) {
        return builder
                .setConnectTimeout(Duration.ofSeconds(2))
                .setReadTimeout(Duration.ofSeconds(3))
                .build();
    }

    /**
     * 账号注销专用出站客户端：逐个服务清理数据可能较慢，放宽读取超时到 15s。
     * 与登录主链路隔离，避免长事务占满认证请求线程。
     */
    @Bean
    public RestTemplate accountDeletionRestTemplate(RestTemplateBuilder builder) {
        return builder
                .setConnectTimeout(Duration.ofSeconds(3))
                .setReadTimeout(Duration.ofSeconds(15))
                .build();
    }
}
