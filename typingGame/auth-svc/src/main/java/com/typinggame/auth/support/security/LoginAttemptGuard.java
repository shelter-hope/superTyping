package com.typinggame.auth.support.security;

import com.typinggame.common.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 登录失败锁定：按用户名在 Redis 累计连续失败次数，达到阈值后在冷却期内拒绝登录。
 *
 * <p>为什么放在 Redis：auth-svc 可多实例部署，本地内存计数无法共享；TTL 到期自动解锁，
 * 无需额外清理任务。Redis 不可用时降级为放行并告警——密码校验仍是主防线，
 * 锁定只做纵向防护，不能因旁路故障把正常用户挡在门外。
 *
 * <p>已知边界：按用户名计数无法阻止攻击者用多个用户名刷密码，也无法避免恶意锁定他人账号；
 * 分布式 IP 限流应在网关层另行承担。
 */
@Component
public class LoginAttemptGuard {

    private static final Logger log = LoggerFactory.getLogger(LoginAttemptGuard.class);

    private static final String KEY_PREFIX = "auth:login:fail:";

    private final StringRedisTemplate redisTemplate;
    private final int maxFailures;
    private final long lockMinutes;

    public LoginAttemptGuard(StringRedisTemplate redisTemplate,
                             @Value("${auth.login.max-failures:5}") int maxFailures,
                             @Value("${auth.login.lock-minutes:15}") long lockMinutes) {
        this.redisTemplate = redisTemplate;
        this.maxFailures = Math.max(1, maxFailures);
        this.lockMinutes = Math.max(1, lockMinutes);
    }

    /** 登录前置检查：命中冷却期直接返回 429，避免继续比对密码。 */
    public void ensureNotLocked(String username) {
        String key = key(username);
        String value;
        try {
            value = redisTemplate.opsForValue().get(key);
        } catch (Exception exception) {
            log.warn("登录失败计数读取失败，按未锁定放行：error={}", exception.getMessage());
            return;
        }
        if (value == null) {
            return;
        }
        long failures = parseFailures(value);
        if (failures < maxFailures) {
            return;
        }
        throw new BusinessException(429, "登录失败次数过多，请 " + remainingMinutes(key) + " 分钟后重试");
    }

    /** 记录一次账密错误；达到阈值时 ensureNotLocked 会自动转为 429。 */
    public void recordFailure(String username) {
        try {
            String key = key(username);
            Long count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redisTemplate.expire(key, lockMinutes, TimeUnit.MINUTES);
            }
        } catch (Exception exception) {
            log.warn("登录失败计数写入失败，本次不累计：error={}", exception.getMessage());
        }
    }

    /** 登录成功后清零，避免历史失败影响后续登录。 */
    public void clear(String username) {
        try {
            redisTemplate.delete(key(username));
        } catch (Exception exception) {
            log.warn("登录失败计数清理失败：error={}", exception.getMessage());
        }
    }

    private long remainingMinutes(String key) {
        try {
            Long ttlSeconds = redisTemplate.getExpire(key, TimeUnit.SECONDS);
            if (ttlSeconds == null || ttlSeconds <= 0) {
                return lockMinutes;
            }
            return Math.max(1, (ttlSeconds + 59) / 60);
        } catch (Exception exception) {
            return lockMinutes;
        }
    }

    private long parseFailures(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            // 脏值不阻塞登录，按 0 处理，下一次失败会重新累计
            return 0L;
        }
    }

    private String key(String username) {
        return KEY_PREFIX + (username == null ? "" : username.trim());
    }
}
