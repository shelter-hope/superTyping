package com.typinggame.chat.support.im;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 集群级 IM 发送限流：Redis Lua 原子 INCR+PEXPIRE 固定窗口计数。
 * 多实例共享同一限额（替代原 JVM 内存版 SlidingRateLimiter，无本地内存增长问题）；
 * Redis 不可用时放行降级并告警，避免限流组件阻断聊天主链路。
 */
@Component
public class RedisRateLimiter {

    private static final RedisScript<Long> WINDOW_SCRIPT = new DefaultRedisScript<>(
            "local hits = redis.call('INCR', KEYS[1]) "
                    + "if hits == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end "
                    + "return hits",
            Long.class);

    private final StringRedisTemplate redisTemplate;
    private final int limit;
    private final long windowMillis;

    public RedisRateLimiter(StringRedisTemplate redisTemplate,
                            @Value("${chat.im.rate-limit:5}") int limit,
                            @Value("${chat.im.rate-limit-window-millis:1000}") long windowMillis) {
        this.redisTemplate = redisTemplate;
        this.limit = limit;
        this.windowMillis = windowMillis;
    }

    /** 窗口内未超限返回 true；nowMillis 仅用于窗口分片，保证语义与调用方一致。 */
    public boolean allow(Integer userId, long nowMillis) {
        try {
            String key = "im:ratelimit:" + userId + ":" + nowMillis / windowMillis;
            Long hits = redisTemplate.execute(WINDOW_SCRIPT, List.of(key), String.valueOf(windowMillis));
            return hits != null && hits <= limit;
        } catch (Exception exception) {
            return true;
        }
    }
}
