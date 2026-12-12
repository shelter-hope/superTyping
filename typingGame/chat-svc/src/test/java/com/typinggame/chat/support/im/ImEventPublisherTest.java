package com.typinggame.chat.support.im;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 即时消息广播契约：事件序列化后发送到统一频道，序列化失败包装为明确异常。
 */
class ImEventPublisherTest {

    @Test
    void publishSerializesAndSendsToChannel() throws Exception {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ObjectMapper objectMapper = new ObjectMapper();
        ImEventPublisher publisher = new ImEventPublisher(redisTemplate, objectMapper);

        java.util.LinkedHashMap<String, Object> event = new java.util.LinkedHashMap<>();
        event.put("type", "message");
        event.put("id", 1);
        publisher.publish(event);

        verify(redisTemplate).convertAndSend(ImEventPublisher.CHANNEL, "{\"type\":\"message\",\"id\":1}");
    }

    @Test
    void publishWrapsSerializationFailure() throws Exception {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ObjectMapper objectMapper = mock(ObjectMapper.class);
        when(objectMapper.writeValueAsString(any()))
                .thenThrow(new JsonProcessingException("boom") { });
        ImEventPublisher publisher = new ImEventPublisher(redisTemplate, objectMapper);

        assertThrows(IllegalStateException.class, () -> publisher.publish(Map.of("a", 1)));
    }
}
