package com.typinggame.game.support.rule;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 规则失效广播：键必须发到约定频道；Redis 故障不得影响发布规则主流程。
 */
class RuleConfigInvalidationPublisherTest {

    private final StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
    private final RuleConfigInvalidationPublisher publisher = new RuleConfigInvalidationPublisher(redisTemplate);

    @Test
    void publishSendsRuleKeyToChannel() {
        publisher.publish("difficulty");

        verify(redisTemplate).convertAndSend(RuleConfigInvalidationPublisher.CHANNEL, "difficulty");
    }

    @Test
    void publishSwallowsRedisFailure() {
        when(redisTemplate.convertAndSend(anyString(), anyString()))
                .thenThrow(new IllegalStateException("redis down"));

        assertDoesNotThrow(() -> publisher.publish("genetic"));
    }
}
