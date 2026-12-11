package com.typinggame.game.config;

import com.typinggame.common.security.JwtAuthenticationFilter;
import com.typinggame.common.security.SecurityChainFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * game-core 安全配置：排行榜部分读接口公开，内部引导/玩家数据接口仅集群内可达，其余需 JWT。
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
                .permit("/swagger-ui/**")
                .permit("/v3/api-docs/**")
                // 排行榜公开读。my-rank 不在此列，仍要登录。
                .permit(HttpMethod.GET, "/api/v1/leaderboard")
                .permit(HttpMethod.GET, "/api/v1/leaderboard/period")
                .permit(HttpMethod.GET, "/api/v1/leaderboard/search")
                .permit(HttpMethod.GET, "/api/v1/leaderboard/details")
                // 开放读 API：凭据由网关统一校验（X-API-Key），服务侧仅放行读方法
                .permit(HttpMethod.GET, "/api/v1/open/**")
                .requireRole("/api/v1/internal/admin/**", "ADMIN")
                .permit("/api/v1/internal/bootstrap-user/**")
                .permit("/api/v1/internal/player-data/**")
                // 账号注销编排入口：仅服务间调用，网关已对 /internal/ 统一 404
                .permit("/api/v1/internal/accounts/**")
                .build(http);
    }
}
