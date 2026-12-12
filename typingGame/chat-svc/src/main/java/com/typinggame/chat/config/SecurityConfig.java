package com.typinggame.chat.config;

import com.typinggame.common.security.JwtAuthenticationFilter;
import com.typinggame.common.security.SecurityChainFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * chat-svc 安全配置：/ws 握手由票据/JWT 拦截器自行校验，因此放行到过滤器链之外；
 * 其余放行清单见下方，顺序即优先级。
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
                // IM 握手 /ws/**：?ticket= 一次性票据由 WsTicketService 校验，?token= JWT 兜底由 ImHandshakeInterceptor 校验
                .permit("/ws", "/ws/**")
                .requireRole("/api/v1/internal/admin/**", "ADMIN")
                // 账号注销编排入口：仅服务间调用，网关已对 /internal/ 统一 404
                .permit("/api/v1/internal/accounts/**")
                // 通知平台服务间发布：好友/游戏/任务事件写入统一通知中心
                .permit("/api/v1/internal/notifications/**")
                .build(http);
    }
}
