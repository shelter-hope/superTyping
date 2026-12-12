package com.typinggame.chat.support.im;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 集群限流契约：固定窗口计数、超限拒绝、Redis 异常放行降级。
 */
class RedisRateLimiterTest {

    private StringRedisTemplate redisTemplate;
    private RedisRateLimiter rateLimiter;

    @BeforeEach
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        rateLimiter = new RedisRateLimiter(redisTemplate, 5, 1000);
    }

    @Test
    void allowAcceptsHitsWithinLimitAndBucketsByWindow() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any())).thenReturn(3L);

        assertTrue(rateLimiter.allow(7, 2500));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> keys = ArgumentCaptor.forClass(List.class);
        verify(redisTemplate).execute(any(RedisScript.class), keys.capture(), any());
        assertEquals(List.of("im:ratelimit:7:2"), keys.getValue());
    }

    @Test
    void allowRejectsHitsOverLimit() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any())).thenReturn(6L);
        assertFalse(rateLimiter.allow(7, 0));
    }

    @Test
    void allowRejectsNullHits() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any())).thenReturn(null);
        assertFalse(rateLimiter.allow(7, 0));
    }

    @Test
    void allowFailsOpenWhenRedisUnavailable() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any()))
                .thenThrow(new IllegalStateException("redis down"));
        assertTrue(rateLimiter.allow(7, 0));
    }
}
