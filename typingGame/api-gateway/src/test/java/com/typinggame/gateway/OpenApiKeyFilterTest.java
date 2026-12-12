package com.typinggame.gateway;

import com.typinggame.gateway.support.apikey.ApiKeyValidation;
import com.typinggame.gateway.support.apikey.ApiKeyValidator;
import com.typinggame.gateway.support.apikey.OpenApiScopes;
import com.typinggame.gateway.support.limit.KeyDigest;
import com.typinggame.gateway.support.limit.RateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 开放读 API Key 过滤器行为：放行/401/403/404/429/503、按密钥摘要限流、明文头不透传。
 */
class OpenApiKeyFilterTest {

    private final AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

    private static RateLimiter allowAll() {
        return (key, nowMillis) -> Mono.just(true);
    }

    private static RateLimiter alwaysReject() {
        return (key, nowMillis) -> Mono.just(false);
    }

    private OpenApiKeyFilter filter(ApiKeyValidator validator, RateLimiter limiter) {
        return new OpenApiKeyFilter(validator, limiter);
    }

    private GatewayFilterChain forwardingChain() {
        return exchange -> {
            forwarded.set(exchange);
            return Mono.empty();
        };
    }

    private MockServerWebExchange exchange(String path, String apiKey) {
        MockServerHttpRequest.BaseBuilder<?> builder = MockServerHttpRequest.get(path);
        if (apiKey != null) {
            builder.header(OpenApiKeyFilter.API_KEY_HEADER, apiKey);
        }
        return MockServerWebExchange.from(builder.build());
    }

    @Test
    void nonOpenPathIsNotValidated() {
        OpenApiKeyFilter filter = filter(key -> {
            throw new AssertionError("非开放路径不应触发密钥校验");
        }, (key, nowMillis) -> {
            throw new AssertionError("非开放路径不应触发限流");
        });

        filter.filter(exchange("/api/v1/leaderboard", null), forwardingChain()).block();

        assertNotNull(forwarded.get());
    }

    @Test
    void missingKeyIsRejectedWith401() {
        OpenApiKeyFilter filter = filter(key -> {
            throw new AssertionError("缺少密钥不应调用校验服务");
        }, alwaysReject());
        MockServerWebExchange exchange = exchange("/api/v1/open/leaderboard", null);

        filter.filter(exchange, forwardingChain()).block();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        assertTrue(exchange.getResponse().getBodyAsString().block().contains("缺少 API Key"));
        assertNull(forwarded.get());
    }

    @Test
    void invalidKeyIsRejectedWith401() {
        OpenApiKeyFilter filter = filter(
                key -> Mono.just(new ApiKeyValidation(true, false, Set.of(), false)), allowAll());
        MockServerWebExchange exchange = exchange("/api/v1/open/leaderboard", "kd_invalid");

        filter.filter(exchange, forwardingChain()).block();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        assertNull(forwarded.get());
    }

    @Test
    void missingScopeIsRejectedWith403() {
        OpenApiKeyFilter filter = filter(
                key -> Mono.just(new ApiKeyValidation(true, true, Set.of(OpenApiScopes.SCOPE_DICTIONARY_READ), false)),
                allowAll());
        MockServerWebExchange exchange = exchange("/api/v1/open/leaderboard", "kd_scope");

        filter.filter(exchange, forwardingChain()).block();

        assertEquals(HttpStatus.FORBIDDEN, exchange.getResponse().getStatusCode());
        assertTrue(exchange.getResponse().getBodyAsString().block().contains(OpenApiScopes.SCOPE_LEADERBOARD_READ));
    }

    @Test
    void unregisteredOpenPathIs404() {
        OpenApiKeyFilter filter = filter(
                key -> Mono.just(new ApiKeyValidation(true, true, Set.of(), false)), allowAll());

        MockServerWebExchange exchange = exchange("/api/v1/open/unknown", "kd_x");
        filter.filter(exchange, forwardingChain()).block();

        assertEquals(HttpStatus.NOT_FOUND, exchange.getResponse().getStatusCode());
        assertNull(forwarded.get());
    }

    @Test
    void validatorFailureIsFailClosed503() {
        OpenApiKeyFilter filter = filter(
                key -> Mono.error(new IllegalStateException("auth-svc down")), allowAll());
        MockServerWebExchange exchange = exchange("/api/v1/open/dictionaries", "kd_x");

        filter.filter(exchange, forwardingChain()).block();

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exchange.getResponse().getStatusCode());
        assertNull(forwarded.get());
    }

    @Test
    void rateLimitedKeyIsRejectedWith429BeforeValidation() {
        OpenApiKeyFilter filter = filter(key -> {
            throw new AssertionError("限流命中后不应再调用密钥校验");
        }, alwaysReject());
        MockServerWebExchange exchange = exchange("/api/v1/open/leaderboard", "kd_burst");

        filter.filter(exchange, forwardingChain()).block();

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, exchange.getResponse().getStatusCode());
        assertTrue(exchange.getResponse().getBodyAsString().block().contains("频率超限"));
        assertNull(forwarded.get());
    }

    @Test
    void quotaExceededKeyIsRejectedWith429() {
        OpenApiKeyFilter filter = filter(
                key -> Mono.just(new ApiKeyValidation(true, true,
                        Set.of(OpenApiScopes.SCOPE_LEADERBOARD_READ), true)), allowAll());
        MockServerWebExchange exchange = exchange("/api/v1/open/leaderboard", "kd_quota");

        filter.filter(exchange, forwardingChain()).block();

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, exchange.getResponse().getStatusCode());
        assertTrue(exchange.getResponse().getBodyAsString().block().contains("配额"));
        assertNull(forwarded.get());
    }

    @Test
    void rateLimitKeyIsDigestNotPlaintext() {
        AtomicReference<String> limiterKey = new AtomicReference<>();
        RateLimiter capturing = (key, nowMillis) -> {
            limiterKey.set(key);
            return Mono.just(true);
        };
        OpenApiKeyFilter filter = filter(
                key -> Mono.just(new ApiKeyValidation(true, true,
                        Set.of(OpenApiScopes.SCOPE_LEADERBOARD_READ), false)), capturing);

        filter.filter(exchange("/api/v1/open/leaderboard", "kd_secret_value"), forwardingChain()).block();

        assertEquals(KeyDigest.sha256Hex("kd_secret_value"), limiterKey.get());
        assertFalse(limiterKey.get().contains("kd_secret_value"), "限流键不得包含明文密钥");
    }

    @Test
    void validKeyIsForwardedWithoutPlaintextHeader() {
        OpenApiKeyFilter filter = filter(key -> Mono.just(
                new ApiKeyValidation(true, true, Set.of(OpenApiScopes.SCOPE_LEADERBOARD_READ), false)), allowAll());
        MockServerWebExchange exchange = exchange("/api/v1/open/leaderboard/period", "kd_valid");

        filter.filter(exchange, forwardingChain()).block();

        assertNotNull(forwarded.get());
        assertNull(forwarded.get().getRequest().getHeaders().getFirst(OpenApiKeyFilter.API_KEY_HEADER),
                "明文密钥不得透传给下游服务");
    }

    @Test
    void runsBeforeGuardAndRateLimitFilters() {
        OpenApiKeyFilter filter = filter(key -> Mono.just(
                new ApiKeyValidation(true, true, Set.of(OpenApiScopes.SCOPE_LEADERBOARD_READ), false)), allowAll());

        assertEquals(org.springframework.core.Ordered.HIGHEST_PRECEDENCE + 10, filter.getOrder());
    }
}
