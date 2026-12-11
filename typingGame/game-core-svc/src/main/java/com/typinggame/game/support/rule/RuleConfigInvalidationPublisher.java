package com.typinggame.game.support.rule;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 规则变更广播：发布 / 灰度 / 回滚 / 手动刷新后，通知其他实例失效本地 Caffeine 缓存。
 *
 * <p>Redis 不可用时只记告警不抛出：触发变更的实例已先行失效本地缓存，
 * 其他实例最迟在下一次手动刷新或重启时收敛，不能因广播失败阻断管理端主流程。
 */
@Component
public class RuleConfigInvalidationPublisher {
    public static final String CHANNEL = "game:rule-config:invalidate";
    /** 全量失效标记：对应管理端「刷新规则缓存」，收到后所有实例清空 active 与灰度缓存。 */
    public static final String ALL = "*";

    private static final Logger log = LoggerFactory.getLogger(RuleConfigInvalidationPublisher.class);

    private final StringRedisTemplate redisTemplate;

    public RuleConfigInvalidationPublisher(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void publish(String key) {
        try {
            redisTemplate.convertAndSend(CHANNEL, key);
        } catch (Exception exception) {
            log.warn("rule invalidation broadcast failed key={} reason={}", key, exception.getMessage());
        }
    }
}
