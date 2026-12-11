package com.typinggame.gateway;

import com.typinggame.gateway.support.limit.KeyDigest;
import com.typinggame.gateway.support.limit.RateLimiter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * 网关统一守卫：内部路径 404、IP/用户限流、traceId 生成与透传。
 * 限流实现由 RateLimitConfig 按配置选择内存或 Redis，本过滤器只负责编排与 429 转换。
 */
@Component
public class GatewayGuardFilter implements GlobalFilter, Ordered {
    private final RateLimiter ipLimiter;
    private final RateLimiter userLimiter;

    public GatewayGuardFilter(@Qualifier("ipRateLimiter") RateLimiter ipLimiter,
                              @Qualifier("userRateLimiter") RateLimiter userLimiter) {
        this.ipLimiter = ipLimiter;
        this.userLimiter = userLimiter;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (path != null && path.contains("/internal/")) {
            exchange.getResponse().setStatusCode(HttpStatus.NOT_FOUND);
            return exchange.getResponse().setComplete();
        }
        long now = System.currentTimeMillis();
        String address = exchange.getRequest().getRemoteAddress() == null
                ? "unknown"
                : String.valueOf(exchange.getRequest().getRemoteAddress().getAddress().getHostAddress());
        return ipLimiter.allow(address, now)
                .flatMap(ipAllowed -> Boolean.FALSE.equals(ipAllowed) ? Mono.just(false) : allowUser(exchange, now))
                .flatMap(allowed -> Boolean.FALSE.equals(allowed) ? reject(exchange) : forward(exchange, chain));
    }

    private Mono<Boolean> allowUser(ServerWebExchange exchange, long now) {
        String authorization = exchange.getRequest().getHeaders().getFirst("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return Mono.just(true);
        }
        return userLimiter.allow(KeyDigest.sha256Hex(authorization.substring(7)), now);
    }

    private Mono<Void> reject(ServerWebExchange exchange) {
        exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        return exchange.getResponse().setComplete();
    }

    private Mono<Void> forward(ServerWebExchange exchange, GatewayFilterChain chain) {
        final String traceId = normalizeTraceId(exchange.getRequest().getHeaders().getFirst("X-Trace-Id"));
        exchange.getResponse().getHeaders().set("X-Trace-Id", traceId);
        // 把 traceId 透传给下游服务：服务侧 TraceIdFilter 写入 MDC，日志可按同一 ID 串联
        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(headers -> headers.set("X-Trace-Id", traceId))
                .build();
        return chain.filter(exchange.mutate().request(request).build());
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    /** 只接受长度 8–64 的字母数字/连字符；非法值重新生成，避免把任意内容回写响应头。 */
    private static String normalizeTraceId(String candidate) {
        if (candidate == null) {
            return java.util.UUID.randomUUID().toString();
        }
        String trimmed = candidate.trim();
        if (trimmed.length() < 8 || trimmed.length() > 64 || !trimmed.matches("[A-Za-z0-9-]+")) {
            return java.util.UUID.randomUUID().toString();
        }
        return trimmed;
    }
}
