package com.typinggame.gateway.config;

import com.typinggame.gateway.support.limit.InMemoryRateLimiter;
import com.typinggame.gateway.support.limit.RateLimiter;
import com.typinggame.gateway.support.limit.RedisRateLimiter;
import com.typinggame.gateway.support.limit.WindowLimiter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;

/**
 * 网关限流装配：默认单实例内存固定窗口；typing.gateway.rate-limit.backend=redis 时
 * 改用 Redis 原子计数，多实例共享同一限额。两种实现对外语义一致（超限返回 429）。
 */
@Configuration
public class RateLimitConfig {

    private static final String BACKEND_PROPERTY = "typing.gateway.rate-limit.backend";
    private static final String WINDOW_PROPERTY = "typing.gateway.rate-limit.window-millis";
    private static final String TIMEOUT_PROPERTY = "typing.gateway.rate-limit.timeout-millis";
    private static final String MAX_BUCKETS_PROPERTY = "typing.gateway.rate-limit.max-buckets";

    private final Environment environment;

    public RateLimitConfig(Environment environment) {
        this.environment = environment;
    }

    @Bean
    public RateLimiter ipRateLimiter(ObjectProvider<ReactiveStringRedisTemplate> redisTemplateProvider) {
        return create("gw:ratelimit:ip", "typing.gateway.ip-per-second", 30, redisTemplateProvider);
    }

    @Bean
    public RateLimiter userRateLimiter(ObjectProvider<ReactiveStringRedisTemplate> redisTemplateProvider) {
        return create("gw:ratelimit:user", "typing.gateway.user-per-second", 20, redisTemplateProvider);
    }

    /** 开放读 API 按密钥限流：key 为密钥 SHA-256 摘要，避免明文进入桶/Redis。 */
    @Bean
    public RateLimiter openApiRateLimiter(ObjectProvider<ReactiveStringRedisTemplate> redisTemplateProvider) {
        return create("gw:ratelimit:openapi", "typing.gateway.open-api.per-second", 20, redisTemplateProvider);
    }

    private RateLimiter create(String keyPrefix,
                               String limitProperty,
                               int defaultLimit,
                               ObjectProvider<ReactiveStringRedisTemplate> redisTemplateProvider) {
        int limit = environment.getProperty(limitProperty, Integer.class, defaultLimit);
        if (limit < 1) {
            throw new IllegalStateException(limitProperty + " 必须为正数");
        }
        long windowMillis = environment.getProperty(WINDOW_PROPERTY, Long.class, 1000L);
        String backend = environment.getProperty(BACKEND_PROPERTY, "memory");
        if (!"redis".equalsIgnoreCase(backend)) {
            int maxBuckets = environment.getProperty(MAX_BUCKETS_PROPERTY, Integer.class, 20000);
            return new InMemoryRateLimiter(new WindowLimiter(limit, windowMillis, maxBuckets));
        }
        ReactiveStringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
        if (redisTemplate == null) {
            // 显式声明 redis 后端却拿不到客户端属于配置错误，不能静默退回内存（会悄悄失去多实例一致性）
            throw new IllegalStateException(BACKEND_PROPERTY + "=redis 但 Redis 客户端未装配");
        }
        long timeoutMillis = environment.getProperty(TIMEOUT_PROPERTY, Long.class, 300L);
        return new RedisRateLimiter(redisTemplate, keyPrefix, limit, windowMillis, timeoutMillis);
    }
}
