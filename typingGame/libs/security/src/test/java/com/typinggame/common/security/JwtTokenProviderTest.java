package com.typinggame.common.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JWT 契约守护：签发/解析、角色白名单降级、改密与 MFA 受限标记、异常令牌不误判。
 */
class JwtTokenProviderTest {

    private static final String RAW_SECRET = "0123456789abcdef0123456789abcdef";

    private JwtTokenProvider provider;

    @BeforeEach
    void setUp() throws Exception {
        provider = new JwtTokenProvider();
        setField("jwtSecret", Base64.getEncoder().encodeToString(RAW_SECRET.getBytes(StandardCharsets.UTF_8)));
        setField("jwtExpiration", 60_000L);
        setField("jwtRefreshExpiration", 600_000L);
    }

    @Test
    void signsAndParsesAccessToken() {
        String token = provider.generateToken(42, "admin");

        assertThat(provider.validateToken(token)).isTrue();
        assertThat(provider.getUserIdFromToken(token)).isEqualTo(42);
        assertThat(provider.getRoleFromToken(token)).isEqualTo("admin");
        assertThat(provider.getTokenType(token)).isEqualTo("access");
        assertThat(provider.getTokenId(token)).isNotBlank();
        assertThat(provider.getExpiration(token).getTime())
                .isBetween(System.currentTimeMillis() + 50_000, System.currentTimeMillis() + 65_000);
    }

    @Test
    void normalizesRoleAndFallsBackToUserForUnknownValues() {
        assertThat(provider.getRoleFromToken(provider.generateToken(1, " ADMIN "))).isEqualTo("admin");
        assertThat(provider.getRoleFromToken(provider.generateToken(1, "superuser"))).isEqualTo("user");
        assertThat(provider.getRoleFromToken(provider.generateToken(1, null))).isEqualTo("user");
    }

    @Test
    void marksPasswordChangeAndMfaEnrollmentOnlyWhenRequested() {
        String restricted = provider.generateToken(7, "user", true, true);
        String normal = provider.generateToken(7, "user", false, false);

        assertThat(provider.isPasswordChangeRequired(restricted)).isTrue();
        assertThat(provider.isMfaEnrollmentRequired(restricted)).isTrue();
        assertThat(provider.isPasswordChangeRequired(normal)).isFalse();
        assertThat(provider.isMfaEnrollmentRequired(normal)).isFalse();
    }

    @Test
    void signsMfaChallengeTokenWithOptionalUsername() {
        String withName = provider.generateMfaChallengeToken(9, "ann", 30_000);
        String withoutName = provider.generateMfaChallengeToken(9, "  ", 30_000);

        assertThat(provider.getTokenType(withName)).isEqualTo("mfa_challenge");
        assertThat(provider.getUsernameFromToken(withName)).isEqualTo("ann");
        assertThat(provider.getUsernameFromToken(withoutName)).isNull();
        assertThat(provider.validateToken(withoutName)).isTrue();
    }

    @Test
    void signsCustomTtlTokenWithAudienceAndScopes() {
        String token = provider.generateToken(11, "user", 120_000L, "game-core", List.of("record:read", "record:write"));

        assertThat(provider.validateToken(token)).isTrue();
        assertThat(provider.getTokenType(token)).isEqualTo("access");
        assertThat(provider.getUserIdFromToken(token)).isEqualTo(11);
    }

    @Test
    void signsRefreshTokenWithRestrictedFlags() {
        String token = provider.generateRefreshToken(5, "support", true, true);

        assertThat(provider.getTokenType(token)).isEqualTo("refresh");
        assertThat(provider.getRoleFromToken(token)).isEqualTo("support");
        assertThat(provider.isPasswordChangeRequired(token)).isTrue();
        assertThat(provider.isMfaEnrollmentRequired(token)).isTrue();
    }

    @Test
    void treatsMissingTokenTypeAsAccessAndMissingFlagsAsFalse() {
        SecretKey key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(
                Base64.getEncoder().encodeToString(RAW_SECRET.getBytes(StandardCharsets.UTF_8))));
        String token = Jwts.builder().subject("3").signWith(key).compact();

        assertThat(provider.getTokenType(token)).isEqualTo("access");
        assertThat(provider.isPasswordChangeRequired(token)).isFalse();
        assertThat(provider.isMfaEnrollmentRequired(token)).isFalse();
    }

    @Test
    void rejectsMalformedTokensWithoutThrowingForFlags() {
        assertThat(provider.validateToken("not-a-jwt")).isFalse();
        assertThat(provider.isPasswordChangeRequired("not-a-jwt")).isFalse();
        assertThat(provider.isMfaEnrollmentRequired("not-a-jwt")).isFalse();
    }

    @Test
    void exposesConfiguredExpirations() {
        assertThat(provider.getJwtExpiration()).isEqualTo(60_000L);
        assertThat(provider.getJwtRefreshExpiration()).isEqualTo(600_000L);
    }

    @Test
    void convenienceOverloadsDelegateWithExpectedDefaults() {
        String access = provider.generateToken(42);
        String refresh = provider.generateRefreshToken(42);
        String refreshWithRole = provider.generateRefreshToken(42, "support");
        String refreshRestricted = provider.generateRefreshToken(42, "support", true);

        assertThat(provider.getUserIdFromToken(access)).isEqualTo(42);
        assertThat(provider.getRoleFromToken(access)).isEqualTo("user");
        assertThat(provider.getTokenType(refresh)).isEqualTo("refresh");
        assertThat(provider.getRoleFromToken(refresh)).isEqualTo("user");
        assertThat(provider.getRoleFromToken(refreshWithRole)).isEqualTo("support");
        assertThat(provider.isPasswordChangeRequired(refreshRestricted)).isTrue();
        assertThat(provider.isMfaEnrollmentRequired(refreshRestricted)).isFalse();
    }

    private void setField(String name, Object value) throws Exception {
        Field field = JwtTokenProvider.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(provider, value);
    }
}
