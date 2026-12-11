package com.typinggame.ai.config;

import com.typinggame.common.security.JwtAuthenticationFilter;
import com.typinggame.common.security.SecurityChainFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

/** ai-svc 安全配置：仅探活与接口文档公开，内部管理端要求 ADMIN，其余需 JWT。 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {
    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return SecurityChainFactory.chain(jwtAuthenticationFilter)
                .permit("/actuator/health", "/actuator/health/**", "/actuator/info")
                .permit("/swagger-ui/**")
                .permit("/v3/api-docs/**")
                .requireRole("/api/v1/internal/admin/**", "ADMIN")
                // 账号注销编排入口：仅服务间调用，网关已对 /internal/ 统一 404
                .permit("/api/v1/internal/accounts/**")
                .build(http);
    }
}
