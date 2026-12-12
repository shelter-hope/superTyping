package com.typinggame.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Component
public class JwtTokenProvider {

    /** 角色白名单：user + 后台角色体系（超级管理员、三域管理员、客服、内容审核）；未知值降级为 user，防止伪造令牌提权。 */
    private static final Set<String> KNOWN_ROLES = Set.of(
            "user", "admin", "platform_admin", "content_admin", "data_admin",
            "support", "content_reviewer");

    /** 「必须先修改密码」声明名：仅存在且为 true 时生效，缺省视为 false。 */
    public static final String MUST_CHANGE_PASSWORD_CLAIM = "mustChangePassword";

    /** 「必须先启用双因素认证」声明名：角色被策略强制且尚未绑定时写入，过滤器据此拦截业务接口。 */
    public static final String MFA_ENROLLMENT_REQUIRED_CLAIM = "mfaEnrollmentRequired";

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${jwt.expiration:86400000}")
    private long jwtExpiration;

    @Value("${jwt.refresh-expiration:604800000}")
    private long jwtRefreshExpiration;

    public String generateToken(Integer userId) {
        return generateToken(userId, "user");
    }

    public String generateToken(Integer userId, String role) {
        return generateToken(userId, role, false);
    }

    /**
     * 签发 access token，并可选写入「必须修改密码」标记。
     * 标记只作为下游过滤器的最小放行依据：带标记的令牌仅能访问改密/登出/me/刷新等白名单端点，
     * 因此无需网关参与解析，旧令牌（无该 claim）自然按 false 处理，保持向后兼容。
     */
    public String generateToken(Integer userId, String role, boolean mustChangePassword) {
        return generateToken(userId, role, mustChangePassword, false);
    }

    /**
     * 签发 access token，同时支持「强制改密」与「强制启用 MFA」两种受限状态。
     * 两个标记都只影响过滤器放行范围，令牌本身仍是合法 access token，前端无需特殊解析密钥。
     */
    public String generateToken(Integer userId, String role, boolean mustChangePassword,
                                boolean mfaEnrollmentRequired) {
        var builder = Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("role", normalizeRole(role))
                .claim("tokenType", "access")
                .id(UUID.randomUUID().toString())
                .expiration(new java.util.Date(System.currentTimeMillis() + jwtExpiration));
        if (mustChangePassword) {
            builder.claim(MUST_CHANGE_PASSWORD_CLAIM, true);
        }
        if (mfaEnrollmentRequired) {
            builder.claim(MFA_ENROLLMENT_REQUIRED_CLAIM, true);
        }
        return builder.signWith(getSignInKey()).compact();
    }

    /**
     * 签发 MFA 登录第二步的短期挑战令牌：仅在密码校验通过且账号已启用 MFA 时返回。
     * tokenType 固定为 mfa_challenge，业务服务的 JwtAuthenticationFilter 只接受 access，天然拒绝该令牌。
     */
    public String generateMfaChallengeToken(Integer userId, String username, long ttlMillis) {
        var builder = Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("tokenType", "mfa_challenge")
                .id(UUID.randomUUID().toString())
                .expiration(new java.util.Date(System.currentTimeMillis() + Math.max(1, ttlMillis)));
        if (username != null && !username.isBlank()) {
            builder.claim("username", username);
        }
        return builder.signWith(getSignInKey()).compact();
    }

    /**
     * 定制 access token（auth-svc 票据交换专用）：显式 TTL + aud 受众 + scope 受限授权。
     * 新 claims（aud/scope）对 JwtAuthenticationFilter 透明——过滤器只读 sub/role/tokenType，
     * 因此本重载签发的令牌可被所有业务服务原样校验，换取 zero 改动兼容。
     */
    public String generateToken(Integer userId, String role, long ttlMillis, String audience, List<String> scopes) {
        var builder = Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("role", normalizeRole(role))
                .claim("tokenType", "access")
                .id(UUID.randomUUID().toString())
                .expiration(new Date(System.currentTimeMillis() + ttlMillis));
        if (audience != null && !audience.isBlank()) {
            builder.audience().add(audience).and();
        }
        // scope 采用 OAuth2 惯例的空格分隔字符串，便于下游按字符串切分校验
        if (scopes != null && !scopes.isEmpty()) {
            builder.claim("scope", String.join(" ", scopes));
        }
        return builder.signWith(getSignInKey()).compact();
    }

    public String generateRefreshToken(Integer userId) {
        return generateRefreshToken(userId, "user");
    }

    public String generateRefreshToken(Integer userId, String role) {
        return generateRefreshToken(userId, role, false);
    }

    /**
     * 签发 refresh token；同样写入改密标记，保证「刷新后仍处于强制改密状态」不会因续签被绕过。
     * 刷新链路本身允许通过（白名单），改密成功后才会重新签发无标记令牌。
     */
    public String generateRefreshToken(Integer userId, String role, boolean mustChangePassword) {
        return generateRefreshToken(userId, role, mustChangePassword, false);
    }

    /** 签发 refresh token；强制改密与强制启用 MFA 标记同样写入，避免续签绕过受限状态。 */
    public String generateRefreshToken(Integer userId, String role, boolean mustChangePassword,
                                       boolean mfaEnrollmentRequired) {
        var builder = Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("role", normalizeRole(role))
                .claim("tokenType", "refresh")
                .id(UUID.randomUUID().toString())
                .expiration(new java.util.Date(System.currentTimeMillis() + jwtRefreshExpiration));
        if (mustChangePassword) {
            builder.claim(MUST_CHANGE_PASSWORD_CLAIM, true);
        }
        if (mfaEnrollmentRequired) {
            builder.claim(MFA_ENROLLMENT_REQUIRED_CLAIM, true);
        }
        return builder.signWith(getSignInKey()).compact();
    }

    public boolean validateToken(String token) {
        try {
            Jwts.parser()
                    .verifyWith(getSignInKey())
                    .build()
                    .parseSignedClaims(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public Integer getUserIdFromToken(String token) {
        Claims claims = extractAllClaims(token);
        return Integer.parseInt(claims.getSubject());
    }

    public String getRoleFromToken(String token) {
        Claims claims = extractAllClaims(token);
        return normalizeRole(claims.get("role", String.class));
    }

    public String getTokenType(String token) {
        Claims claims = extractAllClaims(token);
        String tokenType = claims.get("tokenType", String.class);
        return tokenType == null ? "access" : tokenType;
    }

    public String getTokenId(String token) {
        return extractAllClaims(token).getId();
    }

    /** MFA 挑战令牌中的用户名（用于失败计数）；claim 缺失返回 null，调用方可回落到档案查询。 */
    public String getUsernameFromToken(String token) {
        return extractAllClaims(token).get("username", String.class);
    }

    /**
     * 令牌是否要求先修改密码：claim 缺失或非 true 均返回 false（旧令牌/普通令牌不受影响）；
     * 解析异常同样返回 false，避免异常令牌把请求误判为需改密（真伪由 validateToken 负责）。
     */
    public boolean isPasswordChangeRequired(String token) {
        try {
            Object flag = extractAllClaims(token).get(MUST_CHANGE_PASSWORD_CLAIM);
            return Boolean.TRUE.equals(flag) || "true".equalsIgnoreCase(String.valueOf(flag));
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 令牌是否要求先启用 MFA：claim 缺失/非 true 返回 false；解析异常同样返回 false，
     * 真伪校验由 validateToken 负责，避免异常令牌被误判为受限状态。
     */
    public boolean isMfaEnrollmentRequired(String token) {
        try {
            Object flag = extractAllClaims(token).get(MFA_ENROLLMENT_REQUIRED_CLAIM);
            return Boolean.TRUE.equals(flag) || "true".equalsIgnoreCase(String.valueOf(flag));
        } catch (Exception e) {
            return false;
        }
    }

    public Date getExpiration(String token) {
        return extractAllClaims(token).getExpiration();
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSignInKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private SecretKey getSignInKey() {
        byte[] keyBytes = Decoders.BASE64.decode(jwtSecret);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    private String normalizeRole(String role) {
        if (role == null) {
            return "user";
        }
        String normalized = role.trim().toLowerCase(Locale.ROOT);
        return KNOWN_ROLES.contains(normalized) ? normalized : "user";
    }

    public long getJwtExpiration() {
        return jwtExpiration;
    }

    public long getJwtRefreshExpiration() {
        return jwtRefreshExpiration;
    }
}
