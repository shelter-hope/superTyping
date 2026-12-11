package com.typinggame.auth.support.apikey;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 开放读 API Key 用量统计与每日配额：Redis 按「密钥 + 自然日」计数。
 *
 * <p>配额通过 Lua 原子「先判断后自增」：达到上限的请求不再计数也不放行，避免超限请求稀释真实用量；
 * 未配置配额（0）时只计数不拦截。降级策略：Redis 故障时放行并记录告警，
 * 绝不因配额旁路阻断开放接口主流程（与网关限流的 fail-open 口径一致）。
 * 计数键保留 8 天（覆盖近 7 天窗口），跨天按 Asia/Shanghai 切分，与 AI 配额的自然日口径一致。
 */
@Slf4j
@Component
public class ApiKeyUsageTracker {

    /** 管理端默认展示窗口：今日 + 前 6 天。 */
    public static final int WINDOW_DAYS = 7;
    /** 明细查询天数上限，避免一次拉取过多 Redis 键。 */
    public static final int MAX_DETAIL_DAYS = 30;
    private static final int RETENTION_DAYS = 8;
    private static final String KEY_PREFIX = "openapi:usage:";
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    /**
     * 配额原子判定：ARGV[1]=配额，ARGV[2]=过期秒数。
     * 返回 -1 表示已达上限（不计数）；否则返回自增后的当日计数。
     * 用 Lua 保证「判断 + 自增」原子性，多实例并发下不会超额放行。
     */
    private static final DefaultRedisScript<Long> CONSUME_SCRIPT = new DefaultRedisScript<>(
            "local current = tonumber(redis.call('GET', KEYS[1]) or '0')\n"
                    + "local quota = tonumber(ARGV[1])\n"
                    + "if current >= quota then return -1 end\n"
                    + "local next = redis.call('INCR', KEYS[1])\n"
                    + "if next == 1 then redis.call('EXPIRE', KEYS[1], tonumber(ARGV[2])) end\n"
                    + "return next\n",
            Long.class);

    private final StringRedisTemplate redisTemplate;

    public ApiKeyUsageTracker(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * 校验通过后占用一次当日配额并计数。
     *
     * @param dailyQuota 每日上限，null/0 表示不限额
     * @return allowed=false 表示配额已用尽；Redis 故障时放行
     */
    public QuotaDecision tryAcquire(Long keyId, Long dailyQuota) {
        if (keyId == null || keyId <= 0) {
            return QuotaDecision.ALLOWED;
        }
        long quota = dailyQuota == null ? 0L : dailyQuota;
        try {
            String key = keyOf(keyId, LocalDate.now(ZONE));
            if (quota <= 0) {
                Long count = redisTemplate.opsForValue().increment(key);
                if (count != null && count == 1L) {
                    // 只在首次写入时设置过期：无流量的键 8 天后自然淘汰，不必每天续期
                    redisTemplate.expire(key, Duration.ofDays(RETENTION_DAYS));
                }
                return QuotaDecision.ALLOWED;
            }
            Long result = redisTemplate.execute(CONSUME_SCRIPT, List.of(key), String.valueOf(quota),
                    String.valueOf(Duration.ofDays(RETENTION_DAYS).toSeconds()));
            return Long.valueOf(-1L).equals(result) ? QuotaDecision.EXCEEDED : QuotaDecision.ALLOWED;
        } catch (RuntimeException ex) {
            log.warn("API Key 配额校验失败，已放行: keyId={}", keyId);
            return QuotaDecision.ALLOWED;
        }
    }

    /** 批量汇总今日与近 7 天调用量；Redis 故障返回空 Map，由调用方按 0 展示。 */
    public Map<Long, UsageSummary> summarize(Collection<Long> keyIds) {
        List<Long> ids = validIds(keyIds);
        if (ids.isEmpty()) {
            return Map.of();
        }
        LocalDate today = LocalDate.now(ZONE);
        List<String> keys = new ArrayList<>(ids.size() * WINDOW_DAYS);
        for (Long id : ids) {
            for (int offset = WINDOW_DAYS - 1; offset >= 0; offset--) {
                keys.add(keyOf(id, today.minusDays(offset)));
            }
        }
        List<String> values = multiGet(keys, ids.size());
        if (values == null) {
            return Map.of();
        }
        Map<Long, UsageSummary> result = new HashMap<>(ids.size());
        int index = 0;
        for (Long id : ids) {
            long todayCalls = 0;
            long windowCalls = 0;
            for (int day = 0; day < WINDOW_DAYS; day++) {
                long calls = parseCount(valueAt(values, index++));
                windowCalls += calls;
                if (day == WINDOW_DAYS - 1) {
                    todayCalls = calls;
                }
            }
            result.put(id, new UsageSummary(todayCalls, windowCalls));
        }
        return result;
    }

    /** 单密钥最近 days 天按日明细（时间升序，含今日）；days 收敛到 1–30。 */
    public List<DailyUsage> daily(Long keyId, int days) {
        if (keyId == null || keyId <= 0) {
            return List.of();
        }
        int safeDays = Math.min(Math.max(days, 1), MAX_DETAIL_DAYS);
        LocalDate today = LocalDate.now(ZONE);
        List<String> keys = new ArrayList<>(safeDays);
        for (int offset = safeDays - 1; offset >= 0; offset--) {
            keys.add(keyOf(keyId, today.minusDays(offset)));
        }
        List<String> values = multiGet(keys, 1);
        if (values == null) {
            return List.of();
        }
        List<DailyUsage> result = new ArrayList<>(safeDays);
        for (int index = 0; index < safeDays; index++) {
            result.add(new DailyUsage(today.minusDays(safeDays - 1L - index).toString(),
                    parseCount(valueAt(values, index))));
        }
        return result;
    }

    private List<String> multiGet(List<String> keys, int keyCount) {
        try {
            return redisTemplate.opsForValue().multiGet(keys);
        } catch (RuntimeException ex) {
            log.warn("API Key 调用量查询失败，降级为 0: keyCount={}", keyCount);
            return null;
        }
    }

    private static String valueAt(List<String> values, int index) {
        return index < values.size() ? values.get(index) : null;
    }

    private static long parseCount(String raw) {
        if (raw == null || raw.isBlank()) {
            return 0L;
        }
        try {
            return Math.max(Long.parseLong(raw.trim()), 0L);
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    private static List<Long> validIds(Collection<Long> keyIds) {
        if (keyIds == null) {
            return List.of();
        }
        return keyIds.stream().filter(id -> id != null && id > 0).distinct().toList();
    }

    private static String keyOf(Long keyId, LocalDate date) {
        return KEY_PREFIX + keyId + ":" + date;
    }

    /** 单密钥调用量汇总：last7dCalls 含今日，便于列表直接展示。 */
    public record UsageSummary(long todayCalls, long last7dCalls) {
        public static final UsageSummary EMPTY = new UsageSummary(0L, 0L);
    }

    /** 配额判定结果：quotaExceeded 用于区分「密钥无效」与「配额用尽」。 */
    public record QuotaDecision(boolean allowed, boolean quotaExceeded) {
        public static final QuotaDecision ALLOWED = new QuotaDecision(true, false);
        public static final QuotaDecision EXCEEDED = new QuotaDecision(false, true);
    }

    public record DailyUsage(String date, long calls) {
    }
}
