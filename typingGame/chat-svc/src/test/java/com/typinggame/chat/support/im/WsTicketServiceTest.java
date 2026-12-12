package com.typinggame.chat.support.im;

import com.typinggame.common.security.JwtTokenProvider;
import com.typinggame.common.security.TokenRevocationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * WebSocket 握手票据契约：仅有效 access token 可签发、30 秒 TTL 单次消费、
 * 非法票据格式与脏值一律返回 null。
 */
class WsTicketServiceTest {

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private JwtTokenProvider jwtTokenProvider;
    private TokenRevocationService tokenRevocationService;
    private WsTicketService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        jwtTokenProvider = mock(JwtTokenProvider.class);
        tokenRevocationService = mock(TokenRevocationService.class);
        service = new WsTicketService(redisTemplate, jwtTokenProvider, tokenRevocationService);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    void issueRequiresAccessToken() {
        when(jwtTokenProvider.getTokenType("refresh")).thenReturn("refresh");

        assertThrows(IllegalArgumentException.class, () -> service.issue("refresh", 7));
        verifyNoInteractions(valueOperations);
    }

    @Test
    void issueRequiresNonRevokedToken() {
        when(jwtTokenProvider.getTokenType("access")).thenReturn("access");
        when(tokenRevocationService.isRevoked("access")).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> service.issue("access", 7));
        verify(valueOperations, never()).set(anyString(), anyString(), eq(Duration.ofSeconds(30)));
    }

    @Test
    void issueStoresTicketWithShortTtl() {
        when(jwtTokenProvider.getTokenType("access")).thenReturn("access");
        when(tokenRevocationService.isRevoked("access")).thenReturn(false);

        String ticket = service.issue("access", 7);

        org.junit.jupiter.api.Assertions.assertNotNull(ticket);
        verify(valueOperations).set(eq("im:ticket:" + ticket), eq("7"), eq(Duration.ofSeconds(30)));
    }

    @Test
    void consumeRejectsMalformedTicketsWithoutTouchingRedis() {
        assertNull(service.consume(null));
        assertNull(service.consume("  "));
        assertNull(service.consume("a.b.c"));
        verify(redisTemplate, never()).execute(any(RedisScript.class), anyList());
    }

    @Test
    void consumeReturnsNullWhenTicketMissingOrValueCorrupted() {
        when(redisTemplate.execute(any(RedisScript.class), eq(List.of("im:ticket:t1")))).thenReturn(null);
        assertNull(service.consume("t1"));

        when(redisTemplate.execute(any(RedisScript.class), eq(List.of("im:ticket:t2")))).thenReturn("not-a-number");
        assertNull(service.consume("t2"));
    }

    @Test
    void consumeReturnsStoredUserId() {
        when(redisTemplate.execute(any(RedisScript.class), eq(List.of("im:ticket:t3")))).thenReturn("42");

        assertEquals(Integer.valueOf(42), service.consume("t3"));
    }
}
