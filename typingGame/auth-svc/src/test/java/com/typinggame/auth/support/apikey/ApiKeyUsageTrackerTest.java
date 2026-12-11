package com.typinggame.auth.support.apikey;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * API Key 用量与配额单测：无配额计数、首次写过期、配额放行/拒绝、Redis 故障放行、窗口与明细切分。
 */
class ApiKeyUsageTrackerTest {

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private ApiKeyUsageTracker tracker;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        tracker = new ApiKeyUsageTracker(redisTemplate);
    }

    @Test
    void unlimitedQuotaCountsAndSetsExpiryOnFirstHit() {
        when(valueOperations.increment(anyString())).thenReturn(1L);

        ApiKeyUsageTracker.QuotaDecision decision = tracker.tryAcquire(42L, 0L);

        assertTrue(decision.allowed());
        assertFalse(decision.quotaExceeded());
        String today = LocalDate.now(ZoneId.of("Asia/Shanghai")).toString();
        verify(valueOperations).increment("openapi:usage:42:" + today);
        verify(redisTemplate).expire("openapi:usage:42:" + today, Duration.ofDays(8));
    }

    @Test
    void unlimitedQuotaDoesNotRenewExpiryForExistingCounter() {
        when(valueOperations.increment(anyString())).thenReturn(5L);

        assertTrue(tracker.tryAcquire(42L, null).allowed());

        verify(redisTemplate, never()).expire(anyString(), any(Duration.class));
    }

    @Test
    void quotaAllowsUntilLimitAndRejectsExceeded() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenReturn(5L);
        assertTrue(tracker.tryAcquire(42L, 100L).allowed());

        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenReturn(-1L);
        ApiKeyUsageTracker.QuotaDecision exceeded = tracker.tryAcquire(42L, 100L);

        assertFalse(exceeded.allowed());
        assertTrue(exceeded.quotaExceeded());
    }

    @Test
    void quotaCheckFailsOpenOnRedisFailure() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(Object[].class)))
                .thenThrow(new IllegalStateException("redis down"));
        assertTrue(tracker.tryAcquire(42L, 10L).allowed());

        when(valueOperations.increment(anyString())).thenThrow(new IllegalStateException("redis down"));
        assertTrue(tracker.tryAcquire(42L, 0L).allowed());
        assertTrue(tracker.tryAcquire(null, 10L).allowed());
    }

    @Test
    void summarizeSplitsTodayAndSevenDayWindow() {
        when(valueOperations.multiGet(anyList()))
                .thenReturn(List.of("1", "2", "3", "4", "5", "6", "7"));

        Map<Long, ApiKeyUsageTracker.UsageSummary> summary = tracker.summarize(List.of(42L));

        assertEquals(7L, summary.get(42L).todayCalls());
        assertEquals(28L, summary.get(42L).last7dCalls());
    }

    @Test
    void summarizeDegradesToEmptyMapWhenRedisFails() {
        when(valueOperations.multiGet(anyList())).thenThrow(new IllegalStateException("redis down"));

        assertTrue(tracker.summarize(List.of(42L)).isEmpty());
    }

    @Test
    void dailyReturnsAscendingPointsAndClampsDays() {
        when(valueOperations.multiGet(anyList())).thenReturn(Arrays.asList("2", null, "4"));

        List<ApiKeyUsageTracker.DailyUsage> points = tracker.daily(42L, 3);

        assertEquals(3, points.size());
        assertEquals(2L, points.get(0).calls());
        assertEquals(0L, points.get(1).calls());
        assertEquals(4L, points.get(2).calls());
        String today = LocalDate.now(ZoneId.of("Asia/Shanghai")).toString();
        assertEquals(today, points.get(2).date());
    }

    @Test
    void summarizeSkipsInvalidIds() {
        assertTrue(tracker.summarize(null).isEmpty());
        assertTrue(tracker.summarize(List.of(0L)).isEmpty());
        assertTrue(tracker.daily(null, 7).isEmpty());
    }
}
