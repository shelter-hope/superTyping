package com.typinggame.gateway;

import com.typinggame.gateway.support.limit.RateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 网关守卫行为：内部路径 404、IP/用户超限 429、匿名请求跳过用户限流、traceId 透传。
 */
class GatewayGuardFilterTest {

    private final AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

    private GatewayFilterChain forwardingChain() {
        return exchange -> {
            forwarded.set(exchange);
            return Mono.empty();
        };
    }

    private MockServerWebExchange exchange(String path, String token) {
        MockServerHttpRequest.BaseBuilder<?> builder = MockServerHttpRequest.get(path)
                .remoteAddress(new InetSocketAddress("10.0.0.8", 4567));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return MockServerWebExchange.from(builder.build());
    }

    private static RateLimiter allowAll() {
        return (key, now) -> Mono.just(true);
    }

    private static RateLimiter denyAll() {
        return (key, now) -> Mono.just(false);
    }

    @Test
    void internalPathIsRejectedWith404BeforeRateLimit() {
        GatewayGuardFilter filter = new GatewayGuardFilter(denyAll(), denyAll());
        MockServerWebExchange exchange = exchange("/api/v1/internal/admin/users", null);

        filter.filter(exchange, forwardingChain()).block();

        assertEquals(HttpStatus.NOT_FOUND, exchange.getResponse().getStatusCode());
        assertNull(forwarded.get());
    }

    @Test
    void deniedIpIsRejectedWith429() {
        GatewayGuardFilter filter = new GatewayGuardFilter(denyAll(), allowAll());
        MockServerWebExchange exchange = exchange("/api/v1/game/next", null);

        filter.filter(exchange, forwardingChain()).block();

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, exchange.getResponse().getStatusCode());
        assertNull(forwarded.get());
    }

    @Test
    void deniedUserIsRejectedWith429() {
        GatewayGuardFilter filter = new GatewayGuardFilter(allowAll(), denyAll());
        MockServerWebExchange exchange = exchange("/api/v1/game/next", "token-abc");

        filter.filter(exchange, forwardingChain()).block();

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, exchange.getResponse().getStatusCode());
        assertNull(forwarded.get());
    }

    @Test
    void anonymousRequestSkipsUserLimit() {
        GatewayGuardFilter filter = new GatewayGuardFilter(allowAll(), denyAll());
        MockServerWebExchange exchange = exchange("/api/v1/leaderboard", null);

        filter.filter(exchange, forwardingChain()).block();

        assertNotNull(forwarded.get());
        assertNotNull(exchange.getResponse().getHeaders().getFirst("X-Trace-Id"));
    }

    @Test
    void legalTraceIdIsForwardedToDownstream() {
        GatewayGuardFilter filter = new GatewayGuardFilter(allowAll(), allowAll());
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/leaderboard")
                        .remoteAddress(new InetSocketAddress("10.0.0.8", 4567))
                        .header("X-Trace-Id", "trace-12345678")
                        .build());

        filter.filter(exchange, forwardingChain()).block();

        assertNotNull(forwarded.get());
        assertEquals("trace-12345678", exchange.getResponse().getHeaders().getFirst("X-Trace-Id"));
        assertEquals("trace-12345678", forwarded.get().getRequest().getHeaders().getFirst("X-Trace-Id"));
    }

    @Test
    void illegalTraceIdIsRegenerated() {
        GatewayGuardFilter filter = new GatewayGuardFilter(allowAll(), allowAll());
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/leaderboard")
                        .remoteAddress(new InetSocketAddress("10.0.0.8", 4567))
                        .header("X-Trace-Id", "bad id!")
                        .build());

        filter.filter(exchange, forwardingChain()).block();

        String traceId = exchange.getResponse().getHeaders().getFirst("X-Trace-Id");
        assertNotNull(traceId);
        assertNotEquals("bad id!", traceId);
        assertEquals(36, traceId.length());
    }

    @Test
    void missingRemoteAddressUsesUnknownBucket() {
        GatewayGuardFilter filter = new GatewayGuardFilter(allowAll(), allowAll());
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/leaderboard").build());

        filter.filter(exchange, forwardingChain()).block();

        assertNotNull(forwarded.get());
        assertNotNull(exchange.getResponse().getHeaders().getFirst("X-Trace-Id"));
    }

    @Test
    void nonBearerAuthorizationSkipsUserLimit() {
        GatewayGuardFilter filter = new GatewayGuardFilter(allowAll(), denyAll());
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/leaderboard")
                        .remoteAddress(new InetSocketAddress("10.0.0.8", 4567))
                        .header("Authorization", "Basic abc")
                        .build());

        filter.filter(exchange, forwardingChain()).block();

        assertNotNull(forwarded.get());
    }

    @Test
    void filterRunsAtHighestPrecedence() {
        assertEquals(org.springframework.core.Ordered.HIGHEST_PRECEDENCE,
                new GatewayGuardFilter(allowAll(), allowAll()).getOrder());
    }
}
