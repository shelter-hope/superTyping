package com.typinggame.gateway.support.limit;

import reactor.core.publisher.Mono;

/**
 * 单实例内存限流：委托 {@link WindowLimiter} 做固定窗口计数。
 * 仅适用于单实例或本地开发；多实例部署应改用 Redis 实现，否则各实例独立计数导致总量放大。
 */
public final class InMemoryRateLimiter implements RateLimiter {

    private final WindowLimiter delegate;

    public InMemoryRateLimiter(WindowLimiter delegate) {
        this.delegate = delegate;
    }

    @Override
    public Mono<Boolean> allow(String key, long nowMillis) {
        return Mono.fromSupplier(() -> delegate.allow(key, nowMillis));
    }
}
