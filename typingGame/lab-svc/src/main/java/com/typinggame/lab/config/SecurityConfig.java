package com.typinggame.lab.config;

import com.typinggame.common.security.JwtAuthenticationFilter;
import com.typinggame.common.security.SecurityChainFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

/** lab-svc 安全配置：算法目录与预设公开只读，内部管理端要求 ADMIN，其余需 JWT。 */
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
                .permit(HttpMethod.GET, "/api/v1/lab/algorithms")
                .permit(HttpMethod.GET, "/api/v1/lab/presets")
                .requireRole("/api/v1/internal/admin/**", "ADMIN")
                .build(http);
    }
}
