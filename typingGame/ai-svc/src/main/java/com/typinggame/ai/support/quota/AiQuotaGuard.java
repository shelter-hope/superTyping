package com.typinggame.ai.support.quota;

import com.typinggame.ai.config.AiLlmConfig.AiLlmProperties;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.ai.AiQuotaDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * AI 对话配额：按用户 + 自然日（Asia/Shanghai）在 Redis 计数，限制每日对话次数与输入字符数。
 * 设计取舍：配额属于可用性降级而非安全边界，Redis 异常时放行并记录 warn，不能因旁路故障阻断对话；
 * 计数在调用供应商前预检、成功后累加，避免失败请求扣减额度。
 */
@Slf4j
@Component
public class AiQuotaGuard {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;
    private static final String KEY_PREFIX = "ai:quota:";

    private final StringRedisTemplate redisTemplate;
    private final AiLlmProperties properties;

    public AiQuotaGuard(StringRedisTemplate redisTemplate, AiLlmProperties properties) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    /** 调用前预检；超限抛 429，Redis 故障时放行。 */
    public void ensureWithinQuota(Integer userId, int messageChars) {
        AiLlmProperties.Quota quota = properties.getQuota();
        if (quota.getDailyMessages() <= 0 && quota.getDailyChars() <= 0) {
            return;
        }
        try {
            String day = LocalDate.now(ZONE).format(DAY);
            if (quota.getDailyMessages() > 0) {
                int used = readCount(messageKey(userId, day));
                if (used + 1 > quota.getDailyMessages()) {
                    throw new BusinessException(429, "今日 AI 对话次数已用完，请明天再试。");
                }
            }
            if (quota.getDailyChars() > 0) {
                int used = readCount(charKey(userId, day));
                if (used + messageChars > quota.getDailyChars()) {
                    throw new BusinessException(429, "今日 AI 字符额度已用完，请明天再试。");
                }
            }
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            log.warn("AI 配额预检失败，按放行处理: userId={}, error={}", userId, exception.toString());
        }
    }

    /** 成功调用后累加；计数失败只告警，不影响已生成的回复。 */
    public void recordUsage(Integer userId, int messageChars, int replyChars) {
        AiLlmProperties.Quota quota = properties.getQuota();
        if (quota.getDailyMessages() <= 0 && quota.getDailyChars() <= 0) {
            return;
        }
        try {
            String day = LocalDate.now(ZONE).format(DAY);
            Duration ttl = ttlUntilNextDay();
            if (quota.getDailyMessages() > 0) {
                String key = messageKey(userId, day);
                Long count = redisTemplate.opsForValue().increment(key);
                if (count != null && count == 1L) {
                    redisTemplate.expire(key, ttl);
                }
            }
            if (quota.getDailyChars() > 0) {
                String key = charKey(userId, day);
                Long count = redisTemplate.opsForValue().increment(key, Math.max(0, messageChars + replyChars));
                if (count != null && count == Math.max(0, messageChars + replyChars)) {
                    redisTemplate.expire(key, ttl);
                }
            }
        } catch (Exception exception) {
            log.warn("AI 配额累加失败，忽略本次计数: userId={}, error={}", userId, exception.toString());
        }
    }

    /** 配额快照：limit<=0 时 remaining=-1 表示不限制；Redis 异常返回零值放行。 */
    public AiQuotaDTO snapshot(Integer userId) {
        AiLlmProperties.Quota quota = properties.getQuota();
        int messagesUsed = 0;
        int charsUsed = 0;
        try {
            String day = LocalDate.now(ZONE).format(DAY);
            messagesUsed = readCount(messageKey(userId, day));
            charsUsed = readCount(charKey(userId, day));
        } catch (Exception exception) {
            log.warn("AI 配额查询失败，返回零值: userId={}, error={}", userId, exception.toString());
        }
        return AiQuotaDTO.builder()
                .dailyMessageLimit(quota.getDailyMessages())
                .messagesUsed(messagesUsed)
                .remainingMessages(remaining(quota.getDailyMessages(), messagesUsed))
                .dailyCharLimit(quota.getDailyChars())
                .charsUsed(charsUsed)
                .remainingChars(remaining(quota.getDailyChars(), charsUsed))
                .build();
    }

    private int readCount(String key) {
        String value = redisTemplate.opsForValue().get(key);
        return value == null ? 0 : Integer.parseInt(value);
    }

    private static int remaining(int limit, int used) {
        if (limit <= 0) {
            return -1;
        }
        return Math.max(0, limit - used);
    }

    private static Duration ttlUntilNextDay() {
        LocalDateTime now = LocalDateTime.now(ZONE);
        LocalDateTime nextDay = now.toLocalDate().plusDays(1).atStartOfDay();
        return Duration.between(now, nextDay);
    }

    private static String messageKey(Integer userId, String day) {
        return KEY_PREFIX + userId + ":" + day + ":messages";
    }

    private static String charKey(Integer userId, String day) {
        return KEY_PREFIX + userId + ":" + day + ":chars";
    }
}
