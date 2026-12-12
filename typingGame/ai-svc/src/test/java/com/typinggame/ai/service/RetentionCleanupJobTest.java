package com.typinggame.ai.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 保留期清理任务：只做调度委托，失败必须被吞掉并记录，避免定时线程中断后续调度。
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
        doThrow(new IllegalStateException("数据库暂不可用")).when(cleanupService).cleanup();

        assertDoesNotThrow(job::run);
        verify(cleanupService).cleanup();
    }
}
