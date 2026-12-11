package com.typinggame.dict.config;

import com.typinggame.common.security.JwtAuthenticationFilter;
import com.typinggame.common.security.SecurityChainFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

/** dict-svc 安全配置：词库文件下载公开，内部词库接口仅集群内可达，其余需 JWT。 */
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
                .permit("/swagger-ui/**")
                .permit("/v3/api-docs/**")
                .permit(HttpMethod.GET, "/api/v1/dictionaries/files/**")
                // 开放读 API：凭据由网关统一校验（X-API-Key），服务侧仅放行读方法
                .permit(HttpMethod.GET, "/api/v1/open/**")
                .permit("/api/v1/internal/dictionaries/**")
                // 账号注销编排入口：仅服务间调用，网关已对 /internal/ 统一 404
                .permit("/api/v1/internal/accounts/**")
                .requireRole("/api/v1/internal/admin/**", "ADMIN")
                .build(http);
    }
}
