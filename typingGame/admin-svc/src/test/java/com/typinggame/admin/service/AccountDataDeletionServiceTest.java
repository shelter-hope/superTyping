package com.typinggame.admin.service;

import com.typinggame.admin.repository.AdminOperationLogRepository;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 后台账号注销清理：审计日志只匿名化不删除，空用户直接忽略，保证重复调用幂等。
 */
class AccountDataDeletionServiceTest {

    private final AdminOperationLogRepository repository = mock(AdminOperationLogRepository.class);
    private final AccountDataDeletionService service = new AccountDataDeletionService(repository);

    @Test
    void anonymizesOperatorIdentity() {
        when(repository.anonymizeByOperatorId(7)).thenReturn(3);

        assertTrue(service.deleteUserData(7));
        verify(repository).anonymizeByOperatorId(7);
    }

    @Test
    void nullUserIsIgnored() {
        assertFalse(service.deleteUserData(null));

        verifyNoInteractions(repository);
    }
}
