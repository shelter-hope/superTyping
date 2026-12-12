package com.typinggame.auth.config;

import com.typinggame.common.security.JwtAuthenticationFilter;
import com.typinggame.common.security.SecurityChainFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * auth-svc 安全链配置：与各服务共用 libs/security 的 JWT 过滤器与安全链装配，
 * 本地仅维护放行清单。凭证比对使用 BCrypt（手写校验，与 user-svc 现状一致），不引入 AuthenticationManager。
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
    public BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return SecurityChainFactory.chain(jwtAuthenticationFilter)
                // CORS 统一由 api-gateway 处理，微服务再写一遍会导致重复/冲突的 ACAO 头
                .disableCors()
                .permit("/actuator/health", "/actuator/health/**", "/actuator/info")
                // 匿名入口：登录/注册/刷新；票据 exchange 放行是因为 ticket 本身即一次性凭证，
                // appId 白名单 + Redis 单次消费（getAndDelete）承担鉴权语义
                .permit("/api/v1/auth/login", "/api/v1/auth/signup", "/api/v1/auth/refresh")
                // 登录第二步：匿名入口，凭密码校验后签发的一次性挑战令牌鉴权
                .permit("/api/v1/auth/mfa/login")
                .permit("/api/v1/auth/tickets/exchange")
                // 集群内服务调用；网关已屏蔽含 /internal/ 的外部请求
                .permit("/api/v1/internal/auth/**")
                // 开放读 API Key：网关校验入口 + admin-svc 代理的管理入口（管理员权限在 admin-svc 判定）
                .permit("/api/v1/internal/api-keys/**")
                .permit("/api/v1/internal/admin/api-keys/**")
                .permit("/swagger-ui/**")
                .permit("/v3/api-docs/**")
                .build(http);
    }
}
