package com.typinggame.auth.support.audit;

import com.typinggame.auth.support.client.UserAuditClient;
import com.typinggame.dto.audit.UserAuditAction;
import com.typinggame.dto.audit.UserAuditEventDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 审计上报时机单测：无事务立即上报；有事务必须等 afterCommit，避免占用数据库事务。
 */
@ExtendWith(MockitoExtension.class)
class UserAuditRecorderTest {

    @Mock
    private UserAuditClient client;

    private UserAuditRecorder recorder;

    @BeforeEach
    void setUp() {
        recorder = new UserAuditRecorder(client);
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void reportsImmediatelyWhenNoTransaction() {
        UserAuditEventDTO event = event();

        recorder.record(event);

        verify(client).record(event);
    }

    @Test
    void defersReportUntilTransactionCommits() {
        TransactionSynchronizationManager.initSynchronization();
        UserAuditEventDTO event = event();

        recorder.record(event);

        verifyNoInteractions(client);
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verify(client).record(event);
    }

    private static UserAuditEventDTO event() {
        return new UserAuditEventDTO(7, UserAuditAction.PASSWORD_CHANGE, "修改密码成功", true);
    }
}
