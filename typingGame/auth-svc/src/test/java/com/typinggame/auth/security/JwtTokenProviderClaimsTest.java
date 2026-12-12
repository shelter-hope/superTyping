package com.typinggame.auth.security;

import com.typinggame.common.security.JwtTokenProvider;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.SecretKey;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * JwtTokenProvider 票据交换重载的 claims 契约测试（Phase 2.4 门禁）：
 * aud/scope 必须按参数写入、TTL 生效；同时守护老重载不携带 aud/scope（向后兼容回归）。
 */
class JwtTokenProviderClaimsTest {

    /** 测试用 Base64 密钥（与应用本地配置同一形态，32 字节满足 HS256 要求）。 */
    private static final String SECRET = "H5FQLg1tDHnqxGXoNhAKDvSwQfkQLDa4W+I72dPruXE=";

    private JwtTokenProvider provider;
    private SecretKey key;

    @BeforeEach
    void setUp() {
        provider = new JwtTokenProvider();
        ReflectionTestUtils.setField(provider, "jwtSecret", SECRET);
        ReflectionTestUtils.setField(provider, "jwtExpiration", 86400000L);
        ReflectionTestUtils.setField(provider, "jwtRefreshExpiration", 604800000L);
        key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET));
    }

    private Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }

    @Test
    void customOverloadWritesAudienceScopeAndTtl() {
        long before = System.currentTimeMillis();
        String token = provider.generateToken(42, "user", 600_000L, "finance-demo", List.of("finance", "profile"));
        Claims claims = parse(token);

        assertEquals("42", claims.getSubject());
        assertEquals("user", claims.get("role", String.class));
        assertEquals("access", claims.get("tokenType", String.class));
        assertTrue(claims.getAudience().contains("finance-demo"), "aud 必须包含接入应用 id");
        assertEquals("finance profile", claims.get("scope", String.class), "scope 必须为空格分隔字符串");
        // TTL 10 分钟（±5s 容差）
        long ttl = claims.getExpiration().getTime() - before;
        assertTrue(ttl > 595_000 && ttl <= 600_000, "自定义 TTL 必须生效，实际=" + ttl);
    }

    @Test
    void customOverloadOmitsBlankAudienceAndEmptyScopes() {
        String token = provider.generateToken(1, "user", 60_000L, "  ", List.of());
        Claims claims = parse(token);
        assertTrue(claims.getAudience() == null || claims.getAudience().isEmpty());
        assertNull(claims.get("scope"));
    }

    @Test
    void legacyOverloadKeepsOldClaimsWithoutAudienceScope() {
        String token = provider.generateToken(7, "admin");
        Claims claims = parse(token);
        assertEquals("7", claims.getSubject());
        assertEquals("admin", claims.get("role", String.class));
        assertEquals("access", claims.get("tokenType", String.class));
        assertTrue(claims.getAudience() == null || claims.getAudience().isEmpty());
        assertNull(claims.get("scope"));
    }

    @Test
    void passwordChangeFlagIsWrittenOnlyWhenRequested() {
        String required = provider.generateToken(9, "user", true);
        assertEquals(Boolean.TRUE, parse(required).get(JwtTokenProvider.MUST_CHANGE_PASSWORD_CLAIM, Boolean.class));
        assertTrue(provider.isPasswordChangeRequired(required));

        String normal = provider.generateToken(9, "user", false);
        assertNull(parse(normal).get(JwtTokenProvider.MUST_CHANGE_PASSWORD_CLAIM));
        assertFalse(provider.isPasswordChangeRequired(normal));
    }

    @Test
    void refreshTokenCarriesPasswordChangeFlag() {
        String refresh = provider.generateRefreshToken(9, "user", true);
        Claims claims = parse(refresh);
        assertEquals("refresh", claims.get("tokenType", String.class));
        assertTrue(provider.isPasswordChangeRequired(refresh));
    }

    @Test
    void legacyTokenWithoutFlagIsTreatedAsNotRequired() {
        // 升级前签发的令牌不含 claim，必须按无需改密处理，避免老用户被误锁
        assertFalse(provider.isPasswordChangeRequired(provider.generateToken(9, "user")));
        assertFalse(provider.isPasswordChangeRequired("not-a-jwt"));
    }

    @Test
    void mfaEnrollmentFlagIsWrittenOnlyWhenRequested() {
        String required = provider.generateToken(9, "platform_admin", false, true);
        assertEquals(Boolean.TRUE,
                parse(required).get(JwtTokenProvider.MFA_ENROLLMENT_REQUIRED_CLAIM, Boolean.class));
        assertTrue(provider.isMfaEnrollmentRequired(required));

        String normal = provider.generateToken(9, "platform_admin", false, false);
        assertNull(parse(normal).get(JwtTokenProvider.MFA_ENROLLMENT_REQUIRED_CLAIM));
        assertFalse(provider.isMfaEnrollmentRequired(normal));
        assertFalse(provider.isMfaEnrollmentRequired("not-a-jwt"));
    }

    @Test
    void refreshTokenCarriesMfaEnrollmentFlag() {
        String refresh = provider.generateRefreshToken(9, "platform_admin", false, true);
        Claims claims = parse(refresh);
        assertEquals("refresh", claims.get("tokenType", String.class));
        assertTrue(provider.isMfaEnrollmentRequired(refresh));
    }

    @Test
    void mfaChallengeTokenIsShortLivedAndTyped() {
        long before = System.currentTimeMillis();
        String challenge = provider.generateMfaChallengeToken(42, "alice", 300_000L);
        Claims claims = parse(challenge);

        assertEquals("42", claims.getSubject());
        assertEquals("mfa_challenge", claims.get("tokenType", String.class));
        assertEquals("alice", claims.get("username", String.class));
        assertNull(claims.get("role"), "挑战令牌不应携带角色，避免被当成授权凭据");
        long ttl = claims.getExpiration().getTime() - before;
        assertTrue(ttl > 295_000 && ttl <= 300_000, "挑战令牌 TTL 必须生效，实际=" + ttl);
    }
}
