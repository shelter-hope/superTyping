package com.typinggame.common.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Date;

/**
 * 领域服务接口。
 */
@Slf4j
@Service
public class TokenRevocationService {

    private static final String KEY_PREFIX = "auth:revoked:";
    /** 账号级失效标记：注销后即便旧 token 未单独登记，也必须按用户整体拒绝。 */
    private static final String USER_KEY_PREFIX = "auth:revoked-user:";

    private final StringRedisTemplate redisTemplate;
    private final JwtTokenProvider jwtTokenProvider;

    public TokenRevocationService(StringRedisTemplate redisTemplate, JwtTokenProvider jwtTokenProvider) {
        this.redisTemplate = redisTemplate;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    public void revoke(String token) {
        if (token == null || token.isBlank()) return;
        try {
            String tokenId = jwtTokenProvider.getTokenId(token);
            Date expiration = jwtTokenProvider.getExpiration(token);
            long ttlMillis = expiration.getTime() - System.currentTimeMillis();
            if (tokenId == null || ttlMillis <= 0) return;
            redisTemplate.opsForValue().set(KEY_PREFIX + tokenId, "1", Duration.ofMillis(ttlMillis));
        } catch (Exception ex) {
            log.warn("撤销令牌失败", ex);
        }
    }

    /**
     * 账号注销后按 userId 全量失效：覆盖无法逐一枚举的刷新令牌与其他设备会话。
     * TTL 取刷新令牌有效期即可，过期后旧 token 本身也已不可用。
     */
    public void revokeUser(Integer userId, Duration ttl) {
        if (userId == null || ttl == null || ttl.isZero() || ttl.isNegative()) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(USER_KEY_PREFIX + userId, "1", ttl);
        } catch (Exception ex) {
            log.warn("按用户撤销令牌失败, userId={}", userId, ex);
        }
    }

    /** 账号级失效检查；Redis 异常时按未失效处理，避免基础设施抖动导致全站 401。 */
    public boolean isUserRevoked(Integer userId) {
        if (userId == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(USER_KEY_PREFIX + userId));
        } catch (Exception ex) {
            log.warn("检查账号失效标记失败, userId={}", userId, ex);
            return false;
        }
    }

    public boolean isRevoked(String token) {
        if (token == null || token.isBlank()) return false;
        try {
            String tokenId = jwtTokenProvider.getTokenId(token);
            return tokenId != null && Boolean.TRUE.equals(redisTemplate.hasKey(KEY_PREFIX + tokenId));
        } catch (Exception ex) {
            log.warn("检查令牌撤销状态失败", ex);
            return false;
        }
    }
}
