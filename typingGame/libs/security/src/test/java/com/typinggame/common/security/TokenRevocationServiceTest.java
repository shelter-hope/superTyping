package com.typinggame.common.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 吊销语义：令牌级 TTL 与过期即失效；账号级全量失效；Redis 异常按未吊销降级。
 */
class TokenRevocationServiceTest {

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private JwtTokenProvider jwtTokenProvider;
    private TokenRevocationService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        jwtTokenProvider = mock(JwtTokenProvider.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        service = new TokenRevocationService(redisTemplate, jwtTokenProvider);
    }

    @Test
    void revokeIgnoresBlankToken() {
        service.revoke(null);
        service.revoke("  ");

        verify(valueOperations, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void revokeStoresTokenIdWithRemainingTtl() {
        when(jwtTokenProvider.getTokenId("jwt")).thenReturn("tid-1");
        when(jwtTokenProvider.getExpiration("jwt"))
                .thenReturn(new Date(System.currentTimeMillis() + 60_000));

        service.revoke("jwt");

        ArgumentCaptor<Duration> ttl = ArgumentCaptor.forClass(Duration.class);
        verify(valueOperations).set(eq("auth:revoked:tid-1"), eq("1"), ttl.capture());
        assertThat(ttl.getValue().toMillis()).isPositive().isLessThanOrEqualTo(60_000);
    }

    @Test
    void revokeSkipsExpiredTokenOrMissingTokenId() {
        when(jwtTokenProvider.getTokenId("expired")).thenReturn("tid-2");
        when(jwtTokenProvider.getExpiration("expired"))
                .thenReturn(new Date(System.currentTimeMillis() - 1_000));
        when(jwtTokenProvider.getTokenId("no-id")).thenReturn(null);
        when(jwtTokenProvider.getExpiration("no-id"))
                .thenReturn(new Date(System.currentTimeMillis() + 60_000));

        service.revoke("expired");
        service.revoke("no-id");

        verify(valueOperations, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void revokeSwallowsParsingFailure() {
        when(jwtTokenProvider.getTokenId("broken")).thenThrow(new IllegalStateException("bad"));

        service.revoke("broken");

        verify(valueOperations, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void revokeUserValidatesArguments() {
        service.revokeUser(null, Duration.ofMinutes(5));
        service.revokeUser(9, null);
        service.revokeUser(9, Duration.ZERO);
        service.revokeUser(9, Duration.ofMinutes(-1));

        verify(valueOperations, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void revokeUserStoresAccountLevelFlag() {
        service.revokeUser(9, Duration.ofMinutes(5));

        verify(valueOperations).set(eq("auth:revoked-user:9"), eq("1"), eq(Duration.ofMinutes(5)));
    }

    @Test
    void isUserRevokedReturnsFalseForNullAndOnRedisFailure() {
        when(redisTemplate.hasKey("auth:revoked-user:9")).thenThrow(new IllegalStateException("redis down"));

        assertThat(service.isUserRevoked(null)).isFalse();
        assertThat(service.isUserRevoked(9)).isFalse();
    }

    @Test
    void isUserRevokedReadsAccountFlag() {
        when(redisTemplate.hasKey("auth:revoked-user:9")).thenReturn(true);

        assertThat(service.isUserRevoked(9)).isTrue();
    }

    @Test
    void isRevokedHandlesBlankMissingIdAndRedisFailure() {
        when(jwtTokenProvider.getTokenId("no-id")).thenReturn(null);
        when(jwtTokenProvider.getTokenId("broken")).thenThrow(new IllegalStateException("bad"));

        assertThat(service.isRevoked(null)).isFalse();
        assertThat(service.isRevoked("  ")).isFalse();
        assertThat(service.isRevoked("no-id")).isFalse();
        assertThat(service.isRevoked("broken")).isFalse();
    }

    @Test
    void revokeUserSwallowsRedisFailure() {
        org.mockito.Mockito.doThrow(new IllegalStateException("redis down"))
                .when(valueOperations).set(anyString(), anyString(), any(Duration.class));

        service.revokeUser(9, Duration.ofMinutes(5));

        verify(valueOperations).set(eq("auth:revoked-user:9"), eq("1"), eq(Duration.ofMinutes(5)));
    }

    @Test
    void isRevokedReadsTokenFlag() {
        when(jwtTokenProvider.getTokenId("jwt")).thenReturn("tid-1");
        when(redisTemplate.hasKey("auth:revoked:tid-1")).thenReturn(true);

        assertThat(service.isRevoked("jwt")).isTrue();
    }
}
