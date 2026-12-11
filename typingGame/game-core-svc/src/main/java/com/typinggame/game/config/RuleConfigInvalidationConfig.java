package com.typinggame.game.config;

import com.typinggame.game.domain.game.service.rule.RuleConfigService;
import com.typinggame.game.support.rule.RuleConfigInvalidationPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import java.nio.charset.StandardCharsets;

/**
 * 规则缓存失效订阅端：多实例部署时，任一实例发布规则变更后广播规则键，
 * 其他实例收到后只失效本地缓存、不预加载，避免广播风暴把数据库压力同步放大。
 */
@Configuration
public class RuleConfigInvalidationConfig {

    @Bean
    public RedisMessageListenerContainer ruleConfigInvalidationListener(
            RedisConnectionFactory connectionFactory, RuleConfigService ruleConfigService) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener((message, pattern) ->
                        ruleConfigService.evict(new String(message.getBody(), StandardCharsets.UTF_8)),
                new ChannelTopic(RuleConfigInvalidationPublisher.CHANNEL));
        return container;
    }
}
