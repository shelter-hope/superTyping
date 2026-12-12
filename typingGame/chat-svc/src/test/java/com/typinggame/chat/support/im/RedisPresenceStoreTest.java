package com.typinggame.chat.support.im;

import com.typinggame.common.im.PresenceKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 在线标记读写：上线写入带 TTL 的 Redis 键，下线删除该键。
 */
class RedisPresenceStoreTest {

    private StringRedisTemplate redisTemplate;
    private RedisPresenceStore store;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        store = new RedisPresenceStore(redisTemplate);
    }

    @Test
    void markOnlineWritesKeyWithTtl() {
        store.markOnline(7);
        verify(redisTemplate.opsForValue()).set(PresenceKeys.online(7), "1", PresenceKeys.TTL);
    }

    @Test
    void markOfflineDeletesKey() {
        store.markOffline(7);
        verify(redisTemplate).delete(PresenceKeys.online(7));
    }
}
