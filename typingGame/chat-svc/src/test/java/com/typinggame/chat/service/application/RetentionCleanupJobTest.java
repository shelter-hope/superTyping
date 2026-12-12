package com.typinggame.chat.service.application;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 聊天保留期清理任务：调度只做委托，清理异常必须吞掉，避免定时线程被单次失败终止。
 */
class RetentionCleanupJobTest {

    private final RetentionCleanupService cleanupService = mock(RetentionCleanupService.class);
    private final RetentionCleanupJob job = new RetentionCleanupJob(cleanupService);

    @Test
    void runDelegatesToCleanupService() {
        job.run();

        verify(cleanupService).cleanup();
    }

    @Test
    void runSwallowsRuntimeException() {
        doThrow(new IllegalStateException("清理失败")).when(cleanupService).cleanup();

        assertDoesNotThrow(job::run);
        verify(cleanupService).cleanup();
    }
}
