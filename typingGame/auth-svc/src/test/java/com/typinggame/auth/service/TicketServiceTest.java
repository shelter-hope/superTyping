package com.typinggame.auth.service;

import com.typinggame.auth.config.TicketClientProperties;
import com.typinggame.auth.dto.AppTicketExchangeDTO;
import com.typinggame.auth.dto.ExchangeTokenResponseDTO;
import com.typinggame.auth.dto.TicketResponseDTO;
import com.typinggame.auth.service.impl.TicketServiceImpl;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.common.security.JwtTokenProvider;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 票据领域服务单测（Phase 2.4 门禁）：
 * 覆盖 WS/应用票据键名与 TTL、票据交换签发受限 token、未知 appId 拒绝、单次消费语义。
 * Redis 以 StringRedisTemplate/ValueOperations mock 模拟，JwtTokenProvider 用真实实现验证 claims。
 */
class TicketServiceTest {

    private static final String SECRET = "H5FQLg1tDHnqxGXoNhAKDvSwQfkQLDa4W+I72dPruXE=";

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private TicketServiceImpl ticketService;
    private SecretKey key;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = Mockito.mock(StringRedisTemplate.class);
        valueOperations = Mockito.mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        JwtTokenProvider jwtTokenProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(jwtTokenProvider, "jwtSecret", SECRET);
        ReflectionTestUtils.setField(jwtTokenProvider, "jwtExpiration", 86400000L);
        ReflectionTestUtils.setField(jwtTokenProvider, "jwtRefreshExpiration", 604800000L);

        TicketClientProperties properties = new TicketClientProperties();
        TicketClientProperties.ClientSpec workbench = new TicketClientProperties.ClientSpec();
        workbench.setScopes(List.of("profile", "stats"));
        properties.setClients(Map.of("workbench", workbench));

        ticketService = new TicketServiceImpl(redisTemplate, jwtTokenProvider, properties);
        key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET));
    }

    private Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }

    @Test
    void issueWsTicketStoresUnderChatKeyWith30sTtl() {
        TicketResponseDTO response = ticketService.issueWsTicket(42);

        assertNotNull(response.getTicket());
        assertNull(response.getExpiresIn(), "WS 票据不承诺 expiresIn（对齐 chat-svc 旧形状）");
        // 键格式与 chat-svc WsTicketService.consume 强耦合，必须保持 im:ticket:<uuid>
        verify(valueOperations).set(eq("im:ticket:" + response.getTicket()), eq("42"), eq(Duration.ofSeconds(30)));
    }

    @Test
    void issueAppTicketStoresUnderAuthKeyWith10minTtl() {
        TicketResponseDTO response = ticketService.issueAppTicket(7);

        assertNotNull(response.getTicket());
        assertEquals(600L, response.getExpiresIn());
        verify(valueOperations).set(eq("auth:ticket:" + response.getTicket()), eq("7"), eq(Duration.ofSeconds(600)));
    }

    @Test
    void exchangeSignsRestrictedTokenWithAudienceAndScopes() {
        when(redisTemplate.execute(any(RedisScript.class), eq(List.of("auth:ticket:t-1")))).thenReturn("42");

        AppTicketExchangeDTO request = new AppTicketExchangeDTO();
        request.setTicket("t-1");
        request.setAppId("workbench");
        ExchangeTokenResponseDTO response = ticketService.exchange(request);

        assertEquals("Bearer", response.getTokenType());
        assertEquals(600L, response.getExpiresIn());
        assertEquals("workbench", response.getAppId());
        assertEquals("profile stats", response.getScope());

        Claims claims = parse(response.getAccessToken());
        assertEquals("42", claims.getSubject());
        assertTrue(claims.getAudience().contains("workbench"), "aud 必须锁定接入应用");
        assertEquals("profile stats", claims.get("scope", String.class));
        assertEquals("access", claims.get("tokenType", String.class));
    }

    @Test
    void exchangeRejectsUnknownAppIdBeforeConsumingTicket() {
        AppTicketExchangeDTO request = new AppTicketExchangeDTO();
        request.setTicket("t-2");
        request.setAppId("not-registered");

        BusinessException e = assertThrows(BusinessException.class, () -> ticketService.exchange(request));
        assertEquals(400, e.getCode());
        // 白名单前置：无效 appId 不允许耗掉一次性票据
        verify(redisTemplate, never()).execute(any(RedisScript.class), anyList());
    }

    @Test
    void exchangeFailsWhenTicketMissingOrConsumed() {
        when(redisTemplate.execute(any(RedisScript.class), eq(List.of("auth:ticket:gone")))).thenReturn(null);

        AppTicketExchangeDTO request = new AppTicketExchangeDTO();
        request.setTicket("gone");
        request.setAppId("workbench");

        BusinessException e = assertThrows(BusinessException.class, () -> ticketService.exchange(request));
        assertEquals(401, e.getCode());
    }

    @Test
    void exchangeConsumesTicketExactlyOnce() {
        // 第一次消费取到票据，第二次（重放/并发）同一票据已删除 → null → 401
        when(redisTemplate.execute(any(RedisScript.class), eq(List.of("auth:ticket:t-3")))).thenReturn("9").thenReturn(null);

        AppTicketExchangeDTO first = new AppTicketExchangeDTO();
        first.setTicket("t-3");
        first.setAppId("workbench");
        ticketService.exchange(first);

        BusinessException e = assertThrows(BusinessException.class, () -> ticketService.exchange(first));
        assertEquals(401, e.getCode());
    }
}
