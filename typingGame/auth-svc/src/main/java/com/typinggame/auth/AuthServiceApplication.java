package com.typinggame.auth;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * auth-svc 启动类：认证服务（账号凭证、登录/注册/刷新/吊销、通用票据）。
 * 仅托管 auth_credential 等凭证域实体；用户主数据仍归属 user-svc，跨服务走 internal 接口。
 */
@SpringBootApplication(scanBasePackages = {"com.typinggame.auth", "com.typinggame.common"})
@EntityScan(basePackages = { "com.typinggame.auth.entity" })
@EnableJpaRepositories(basePackages = "com.typinggame.auth.repository")
@EnableDiscoveryClient
public class AuthServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuthServiceApplication.class, args);
    }
}
