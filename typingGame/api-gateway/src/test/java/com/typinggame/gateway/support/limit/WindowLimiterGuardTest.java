package com.typinggame.gateway.support.limit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 固定窗口限流器与摘要工具：参数校验、摘要稳定性与内存实现委托行为。
 */
class WindowLimiterGuardTest {

    @Test
    void constructorRejectsNonPositiveArguments() {
        assertThrows(IllegalArgumentException.class, () -> new WindowLimiter(0, 1000));
        assertThrows(IllegalArgumentException.class, () -> new WindowLimiter(1, 0));
        assertThrows(IllegalArgumentException.class, () -> new WindowLimiter(1, 1000, 0));
    }

    @Test
    void inMemoryLimiterDelegatesToWindow() {
        WindowLimiter window = new WindowLimiter(1, 1000);
        InMemoryRateLimiter limiter = new InMemoryRateLimiter(window);

        assertTrue(limiter.allow("ip:1", 0).block());
        assertTrue(!limiter.allow("ip:1", 1).block());
    }

    @Test
    void keyDigestIsStableHexAndNeverPlaintext() {
        assertEquals(KeyDigest.sha256Hex("kd_secret"), KeyDigest.sha256Hex("kd_secret"));
        assertEquals(64, KeyDigest.sha256Hex("kd_secret").length());
        assertTrue(!KeyDigest.sha256Hex("kd_secret").contains("kd_secret"));
    }
}
