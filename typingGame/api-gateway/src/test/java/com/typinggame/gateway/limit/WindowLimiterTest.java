package com.typinggame.gateway.support.limit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WindowLimiterTest {

    @Test
    void blocksAfterTheWindowIsFullAndOpensOnTheNextWindow() {
        WindowLimiter limiter = new WindowLimiter(2, 1000);
        assertTrue(limiter.allow("ip:1", 0));
        assertTrue(limiter.allow("ip:1", 10));
        assertFalse(limiter.allow("ip:1", 20));
        assertTrue(limiter.allow("user:9", 20));
        assertTrue(limiter.allow("ip:1", 1000));
    }

    @Test
    void windowsAreAlignedToEpochBoundaries() {
        WindowLimiter limiter = new WindowLimiter(1, 1000);
        assertTrue(limiter.allow("ip:1", 999));
        assertTrue(limiter.allow("ip:1", 1000));
        assertFalse(limiter.allow("ip:1", 1999));
        assertTrue(limiter.allow("ip:1", 2000));
    }

    @Test
    void evictsExpiredWindowsAndRejectsNewKeysWhenCurrentWindowIsFull() {
        WindowLimiter limiter = new WindowLimiter(2, 1000, 2);
        assertTrue(limiter.allow("ip:1", 0));
        assertTrue(limiter.allow("ip:2", 10));
        // 当前窗口桶已达上限且无可淘汰项：新 key 拒绝，已有 key 不受影响
        assertFalse(limiter.allow("ip:3", 20));
        assertTrue(limiter.allow("ip:1", 30));
        assertFalse(limiter.allow("ip:1", 40));
        // 进入下一窗口后旧桶被淘汰，可继续接纳新 key
        assertTrue(limiter.allow("ip:3", 1000));
    }
}
