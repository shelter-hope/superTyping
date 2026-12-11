package com.typinggame.gateway.support.limit;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import reactor.core.publisher.Flux;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Redis 分布式限流：窗口内放行/超限拒绝、Redis 故障与超时放行、key 含窗口序号。
 */
class RedisRateLimiterTest {

    private static ReactiveStringRedisTemplate templateReturning(long hits) {
        ReactiveStringRedisTemplate template = mock(ReactiveStringRedisTemplate.class);
        when(template.execute(ArgumentMatchers.<RedisScript<Long>>any(), anyList(), anyList()))
                .thenReturn(Flux.just(hits));
        return template;
    }

    @Test
    void allowsWhenCounterIsWithinLimit() {
        RedisRateLimiter limiter = new RedisRateLimiter(templateReturning(2), "gw:ratelimit:ip", 2, 1000, 100);

        assertTrue(limiter.allow("127.0.0.1", 1500).block());
    }

    @Test
    void blocksWhenCounterExceedsLimit() {
        RedisRateLimiter limiter = new RedisRateLimiter(templateReturning(3), "gw:ratelimit:ip", 2, 1000, 100);

        assertFalse(limiter.allow("127.0.0.1", 1500).block());
    }

    @Test
    void failsOpenWhenRedisErrors() {
        ReactiveStringRedisTemplate template = mock(ReactiveStringRedisTemplate.class);
        when(template.execute(ArgumentMatchers.<RedisScript<Long>>any(), anyList(), anyList()))
                .thenReturn(Flux.error(new IllegalStateException("redis down")));
        RedisRateLimiter limiter = new RedisRateLimiter(template, "gw:ratelimit:user", 1, 1000, 100);

        assertTrue(limiter.allow("digest", 1500).block());
    }

    @Test
    void failsOpenWhenRedisExceedsTimeout() {
        ReactiveStringRedisTemplate template = mock(ReactiveStringRedisTemplate.class);
        when(template.execute(ArgumentMatchers.<RedisScript<Long>>any(), anyList(), anyList()))
                .thenReturn(Flux.never());
        RedisRateLimiter limiter = new RedisRateLimiter(template, "gw:ratelimit:ip", 1, 1000, 50);

        assertTrue(limiter.allow("127.0.0.1", 1500).block());
    }

    @Test
    @SuppressWarnings("unchecked")
    void keyContainsPrefixAndEpochWindowIndex() {
        ReactiveStringRedisTemplate template = templateReturning(1);
        RedisRateLimiter limiter = new RedisRateLimiter(template, "gw:ratelimit:ip", 2, 1000, 100);

        limiter.allow("10.0.0.8", 2500).block();

        ArgumentCaptor<List<String>> keys = ArgumentCaptor.forClass(List.class);
        verify(template).execute(ArgumentMatchers.<RedisScript<Long>>any(), keys.capture(), anyList());
        assertEquals("gw:ratelimit:ip:10.0.0.8:2", keys.getValue().get(0));
    }
}
