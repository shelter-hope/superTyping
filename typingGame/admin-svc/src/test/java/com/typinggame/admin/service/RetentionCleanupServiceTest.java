package com.typinggame.admin.service;

import com.typinggame.admin.repository.AdminOperationLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RetentionCleanupServiceTest {

    private AdminOperationLogRepository operationLogRepository;
    private RetentionCleanupService service;

    @BeforeEach
    void setUp() {
        operationLogRepository = mock(AdminOperationLogRepository.class);
        service = new RetentionCleanupService(operationLogRepository);
        ReflectionTestUtils.setField(service, "logRetentionDays", 365L);
    }

    @Test
    void dryRunOnlyCounts() {
        ReflectionTestUtils.setField(service, "dryRun", true);
        when(operationLogRepository.countByCreateTimeBefore(any())).thenReturn(4L);

        assertThat(service.cleanup()).isEqualTo(4L);

        verify(operationLogRepository, never()).deleteByCreateTimeBefore(any());
    }

    @Test
    void realRunDeletesExpiredLogs() {
        ReflectionTestUtils.setField(service, "dryRun", false);
        when(operationLogRepository.deleteByCreateTimeBefore(any())).thenReturn(4);

        assertThat(service.cleanup()).isEqualTo(4L);

        verify(operationLogRepository).deleteByCreateTimeBefore(any());
    }
}
