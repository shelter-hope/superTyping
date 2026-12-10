package com.typinggame.civ.config;

import com.typinggame.common.security.JwtAuthenticationFilter;
import com.typinggame.common.security.SecurityChainFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 文明树安全策略：时间轴内容属于公开知识，GET /api/v1/civ/** 免登录；
 * 其余路径仍需 JWT，避免本服务被当作匿名入口扩散攻击面。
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
                .disableAnonymous()
                .permit("/actuator/health", "/actuator/health/**", "/actuator/info")
                .permit("/v3/api-docs/**")
                .permit(HttpMethod.GET, "/api/v1/civ/**")
                .build(http);
    }
}
