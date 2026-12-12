package com.typinggame.admin.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 保留期清理任务：调度失败只记录日志，不能让定时线程因单次异常退出。
 */
class RetentionCleanupJobTest {

    private final RetentionCleanupService cleanupService = mock(RetentionCleanupService.class);
    private final RetentionCleanupJob job = new RetentionCleanupJob(cleanupService);

    @Test
    void runDelegatesToCleanup() {
        job.run();

        verify(cleanupService).cleanup();
    }

    @Test
    void runtimeFailureIsSwallowed() {
        doThrow(new IllegalStateException("db down")).when(cleanupService).cleanup();

        assertDoesNotThrow(job::run);
    }
}
