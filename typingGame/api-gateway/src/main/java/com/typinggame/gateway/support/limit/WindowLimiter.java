package com.typinggame.gateway.support.limit;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 单实例固定窗口限流：按 epoch 对齐的窗口计数，超出桶上限时淘汰旧窗口。
 * 桶数量有硬上限，防止大量伪造来源把 JVM 内存撑爆；达到上限后同窗口新 key 直接拒绝。
 */
public final class WindowLimiter {

    private static final int DEFAULT_MAX_BUCKETS = 20_000;

    private final int limit;
    private final long windowMillis;
    private final int maxBuckets;
    private final ConcurrentHashMap<String, long[]> windows = new ConcurrentHashMap<>();
    /** 已执行过淘汰的窗口序号，避免每个请求都做一次全量扫描 */
    private volatile long lastEvictedWindow = Long.MIN_VALUE;

    public WindowLimiter(int limit, long windowMillis) {
        this(limit, windowMillis, DEFAULT_MAX_BUCKETS);
    }

    public WindowLimiter(int limit, long windowMillis, int maxBuckets) {
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be positive");
        }
        if (windowMillis < 1) {
            throw new IllegalArgumentException("windowMillis must be positive");
        }
        if (maxBuckets < 1) {
            throw new IllegalArgumentException("maxBuckets must be positive");
        }
        this.limit = limit;
        this.windowMillis = windowMillis;
        this.maxBuckets = maxBuckets;
    }

    public boolean allow(String key, long nowMillis) {
        long windowIndex = Math.floorDiv(nowMillis, windowMillis);
        if (!reserveCapacity(key, windowIndex)) {
            return false;
        }
        long[] state = windows.compute(key, (ignored, current) -> {
            if (current == null || current[0] != windowIndex) {
                return new long[]{windowIndex, 1};
            }
            current[1] += 1;
            return current;
        });
        return state[1] <= limit;
    }

    private boolean reserveCapacity(String key, long windowIndex) {
        if (windows.size() < maxBuckets) {
            return true;
        }
        if (lastEvictedWindow != windowIndex) {
            windows.entrySet().removeIf(entry -> entry.getValue()[0] < windowIndex);
            lastEvictedWindow = windowIndex;
        }
        // 淘汰后仍满（同窗口内新 key 过多）：拒绝新 key，已有 key 继续按自身计数判定
        return windows.size() < maxBuckets || windows.containsKey(key);
    }
}
