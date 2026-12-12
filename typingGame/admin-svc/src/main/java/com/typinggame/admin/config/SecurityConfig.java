package com.typinggame.admin.config;

import com.typinggame.common.security.JwtAuthenticationFilter;
import com.typinggame.common.security.SecurityChainFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * admin-svc 安全配置：管理入口整体要求 ADMIN，探活公开。
 *
 * <p>ROLE_ADMIN 是粗粒度门槛（三域管理员令牌也带该角色）；细粒度的平台/内容/数据分区准入
 * 由 {@link AdminDomainInterceptor} 在 MVC 层校验，因此这里不重复声明三域角色。
 */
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
                // 账号注销编排入口：仅服务间调用，网关已对 /internal/ 统一 404
                .permit("/api/v1/internal/accounts/**")
                // 用户侧敏感操作审计上报：仅 auth-svc / game-core-svc 调用
                .permit("/api/v1/internal/audit/**")
                .requireRole("/api/v1/admin/**", "ADMIN")
                .build(http);
    }
}
