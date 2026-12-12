package com.typinggame.auth.support.security;

import com.typinggame.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 登录失败锁定单测：覆盖累计、达阈值 429、成功后清零与 Redis 故障降级。
 */
@ExtendWith(MockitoExtension.class)
class LoginAttemptGuardTest {

    private static final String KEY = "auth:login:fail:alice";

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private LoginAttemptGuard guard;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        guard = new LoginAttemptGuard(redisTemplate, 5, 15);
    }

    @Test
    void firstFailureStartsLockWindow() {
        when(valueOperations.increment(KEY)).thenReturn(1L);

        guard.recordFailure("alice");

        verify(redisTemplate).expire(KEY, 15, TimeUnit.MINUTES);
    }

    @Test
    void laterFailuresKeepOriginalWindow() {
        when(valueOperations.increment(KEY)).thenReturn(2L);

        guard.recordFailure("alice");

        verify(redisTemplate, never()).expire(anyString(), org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.any(TimeUnit.class));
    }

    @Test
    void reachingThresholdRejectsWith429() {
        when(valueOperations.get(KEY)).thenReturn("5");
        when(redisTemplate.getExpire(KEY, TimeUnit.SECONDS)).thenReturn(600L);

        assertThatThrownBy(() -> guard.ensureNotLocked("alice"))
                .isInstanceOf(BusinessException.class)
                .satisfies(exception -> {
                    BusinessException businessException = (BusinessException) exception;
                    assertThat(businessException.getCode()).isEqualTo(429);
                    assertThat(businessException.getMessage()).contains("10 分钟");
                });
    }

    @Test
    void belowThresholdStillAllowsAttempt() {
        when(valueOperations.get(KEY)).thenReturn("4");

        assertThatCode(() -> guard.ensureNotLocked("alice")).doesNotThrowAnyException();
    }

    @Test
    void successClearsCounter() {
        guard.clear("alice");

        verify(redisTemplate).delete(KEY);
    }

    @Test
    void redisFailureFailsOpen() {
        when(valueOperations.get(KEY)).thenThrow(new IllegalStateException("redis down"));

        assertThatCode(() -> guard.ensureNotLocked("alice")).doesNotThrowAnyException();
        assertThatCode(() -> guard.recordFailure("alice")).doesNotThrowAnyException();
        assertThatCode(() -> guard.clear("alice")).doesNotThrowAnyException();
    }

    @Test
    void missingCounterAllowsLoginAndNullUsernameUsesEmptyKey() {
        when(valueOperations.get("auth:login:fail:")).thenReturn(null);

        assertThatCode(() -> guard.ensureNotLocked(null)).doesNotThrowAnyException();

        verify(valueOperations).get("auth:login:fail:");
    }

    @Test
    void writeAndDeleteRedisErrorsAreSwallowed() {
        when(valueOperations.increment(KEY)).thenThrow(new IllegalStateException("incr down"));
        doThrow(new IllegalStateException("del down")).when(redisTemplate).delete(KEY);

        assertThatCode(() -> guard.recordFailure("alice")).doesNotThrowAnyException();
        assertThatCode(() -> guard.clear("alice")).doesNotThrowAnyException();
    }

    @Test
    void missingTtlFallsBackToConfiguredLockMinutes() {
        when(valueOperations.get(KEY)).thenReturn("5");
        when(redisTemplate.getExpire(KEY, TimeUnit.SECONDS)).thenReturn(0L);

        assertThatThrownBy(() -> guard.ensureNotLocked("alice"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("15 分钟");
    }

    @Test
    void ttlReadFailureFallsBackToConfiguredLockMinutes() {
        when(valueOperations.get(KEY)).thenReturn("5");
        when(redisTemplate.getExpire(KEY, TimeUnit.SECONDS)).thenThrow(new IllegalStateException("ttl down"));

        assertThatThrownBy(() -> guard.ensureNotLocked("alice"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("15 分钟");
    }

    @Test
    void dirtyCounterValueTreatedAsNotLocked() {
        when(valueOperations.get(KEY)).thenReturn("not-a-number");

        assertThatCode(() -> guard.ensureNotLocked("alice")).doesNotThrowAnyException();
    }
}
