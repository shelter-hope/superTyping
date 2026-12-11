package com.typinggame.ai.support.quota;

import com.typinggame.ai.config.AiLlmConfig;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.ai.AiQuotaDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiQuotaGuardTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private AiQuotaGuard guard;

    @BeforeEach
    void setUp() {
        AiLlmConfig.AiLlmProperties properties = new AiLlmConfig.AiLlmProperties();
        properties.getQuota().setDailyMessages(2);
        properties.getQuota().setDailyChars(100);
        guard = new AiQuotaGuard(redisTemplate, properties);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    void rejectsWhenDailyMessageLimitReached() {
        when(valueOperations.get(contains(":messages"))).thenReturn("2");

        assertThatThrownBy(() -> guard.ensureWithinQuota(7, 10))
                .isInstanceOf(BusinessException.class)
                .satisfies(error -> assertThat(((BusinessException) error).getCode()).isEqualTo(429))
                .hasMessageContaining("对话次数");
    }

    @Test
    void rejectsWhenDailyCharLimitWouldBeExceeded() {
        when(valueOperations.get(contains(":messages"))).thenReturn("0");
        when(valueOperations.get(contains(":chars"))).thenReturn("95");

        assertThatThrownBy(() -> guard.ensureWithinQuota(7, 10))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("字符额度");
    }

    @Test
    void allowsWhenWithinLimits() {
        when(valueOperations.get(anyString())).thenReturn("1");

        assertThatCode(() -> guard.ensureWithinQuota(7, 10)).doesNotThrowAnyException();
    }

    @Test
    void failsOpenWhenRedisUnavailable() {
        when(redisTemplate.opsForValue()).thenThrow(new IllegalStateException("redis down"));

        assertThatCode(() -> guard.ensureWithinQuota(7, 10)).doesNotThrowAnyException();
    }

    @Test
    void recordsUsageAndSetsExpiryOnFirstCount() {
        when(valueOperations.increment(contains(":messages"))).thenReturn(1L);
        when(valueOperations.increment(contains(":chars"), anyLong())).thenReturn(20L);

        guard.recordUsage(7, 10, 10);

        verify(redisTemplate, org.mockito.Mockito.times(2)).expire(anyString(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void snapshotReportsRemainingQuota() {
        when(valueOperations.get(contains(":messages"))).thenReturn("1");
        when(valueOperations.get(contains(":chars"))).thenReturn("30");

        AiQuotaDTO snapshot = guard.snapshot(7);

        assertThat(snapshot.getDailyMessageLimit()).isEqualTo(2);
        assertThat(snapshot.getMessagesUsed()).isEqualTo(1);
        assertThat(snapshot.getRemainingMessages()).isEqualTo(1);
        assertThat(snapshot.getCharsUsed()).isEqualTo(30);
        assertThat(snapshot.getRemainingChars()).isEqualTo(70);
    }
}
