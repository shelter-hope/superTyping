package com.typinggame.gateway.support.limit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;

/**
 * 集群级网关限流：Redis Lua 原子 INCR+PEXPIRE 固定窗口计数，多实例共享同一限额。
 * Redis 不可用或超时时放行并告警：限流是旁路保护，不能因基础设施故障阻断网关主链路。
 */
public final class RedisRateLimiter implements RateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimiter.class);

    private static final RedisScript<Long> WINDOW_SCRIPT = new DefaultRedisScript<>(
            "local hits = redis.call('INCR', KEYS[1]) "
                    + "if hits == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end "
                    + "return hits",
            Long.class);

    private final ReactiveStringRedisTemplate redisTemplate;
    private final String keyPrefix;
    private final int limit;
    private final long windowMillis;
    private final long timeoutMillis;

    public RedisRateLimiter(ReactiveStringRedisTemplate redisTemplate,
                            String keyPrefix,
                            int limit,
                            long windowMillis,
                            long timeoutMillis) {
        this.redisTemplate = redisTemplate;
        this.keyPrefix = keyPrefix;
        this.limit = limit;
        this.windowMillis = windowMillis;
        this.timeoutMillis = timeoutMillis;
    }

    @Override
    public Mono<Boolean> allow(String key, long nowMillis) {
        long windowIndex = Math.floorDiv(nowMillis, windowMillis);
        String redisKey = keyPrefix + ":" + key + ":" + windowIndex;
        return redisTemplate.execute(WINDOW_SCRIPT, List.of(redisKey), List.of(String.valueOf(windowMillis)))
                .next()
                .map(hits -> hits != null && hits <= limit)
                .timeout(Duration.ofMillis(timeoutMillis))
                .onErrorResume(error -> {
                    // 只记录维度与异常类型：key 含令牌摘要，禁止落日志
                    log.warn("网关限流 Redis 不可用，已放行: dimension={} error={}",
                            keyPrefix, error.getClass().getSimpleName());
                    return Mono.just(true);
                });
    }
}
