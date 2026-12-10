package com.typinggame.user.config;

import com.typinggame.common.security.JwtAuthenticationFilter;
import com.typinggame.common.security.SecurityChainFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * user-svc 安全配置：认证已迁 auth-svc（Phase 2.3），本服务只负责「校验请求携带的 JWT 并放行/拒绝」，
 * 不再承载密码编码、AuthenticationManager 等签发侧能力。放行顺序即优先级，由 SecurityChainFactory 统一装配。
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
public class SecurityConfig {
    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return SecurityChainFactory.chain(jwtAuthenticationFilter)
                // CORS 统一由 api-gateway 处理，微服务再写一遍会导致重复/冲突的 ACAO 头
                .disableCors()
                .permit("/actuator/health", "/actuator/health/**", "/actuator/info")
                .permit("/api/public/**")
                .permit("/uploads/**")
                .permit("/swagger-ui/**")
                .permit("/v3/api-docs/**")
                .requireRole("/api/v1/internal/admin/**", "ADMIN")
                // 集群内服务调用；网关已屏蔽含 /internal/ 的外部请求
                .permit("/api/v1/internal/friends/**")
                .permit("/api/v1/internal/users/**")
                .build(http);
    }
}
