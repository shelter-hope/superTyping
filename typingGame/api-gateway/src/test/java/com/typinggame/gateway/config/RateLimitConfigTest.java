package com.typinggame.gateway.config;

import com.typinggame.gateway.support.limit.InMemoryRateLimiter;
import com.typinggame.gateway.support.limit.RedisRateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * 限流装配：默认内存实现、显式 redis 时使用 Redis 实现、redis 后端缺少客户端时启动失败。
 */
class RateLimitConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(RateLimitConfig.class);

    @Test
    void defaultsToInMemoryLimiters() {
        runner.run(context -> {
            assertThat(context).hasBean("ipRateLimiter").hasBean("userRateLimiter").hasBean("openApiRateLimiter");
            assertThat(context.getBean("ipRateLimiter")).isInstanceOf(InMemoryRateLimiter.class);
            assertThat(context.getBean("userRateLimiter")).isInstanceOf(InMemoryRateLimiter.class);
            assertThat(context.getBean("openApiRateLimiter")).isInstanceOf(InMemoryRateLimiter.class);
        });
    }

    @Test
    void usesRedisLimitersWhenBackendIsRedis() {
        runner.withBean(ReactiveStringRedisTemplate.class, () -> mock(ReactiveStringRedisTemplate.class))
                .withPropertyValues("typing.gateway.rate-limit.backend=redis")
                .run(context -> {
                    assertThat(context).hasBean("ipRateLimiter").hasBean("userRateLimiter").hasBean("openApiRateLimiter");
                    assertThat(context.getBean("ipRateLimiter")).isInstanceOf(RedisRateLimiter.class);
                    assertThat(context.getBean("userRateLimiter")).isInstanceOf(RedisRateLimiter.class);
                    assertThat(context.getBean("openApiRateLimiter")).isInstanceOf(RedisRateLimiter.class);
                });
    }

    @Test
    void failsFastWhenRedisBackendHasNoClient() {
        runner.withPropertyValues("typing.gateway.rate-limit.backend=redis")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void rejectsNonPositiveLimit() {
        runner.withPropertyValues("typing.gateway.ip-per-second=0")
                .run(context -> assertThat(context).hasFailed());
    }
}
