package com.typinggame.auth.support.audit;

import com.typinggame.auth.support.client.UserAuditClient;
import com.typinggame.dto.audit.UserAuditEventDTO;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 敏感操作审计上报时机：有事务时延迟到提交后再调用远端，避免审计超时占用数据库事务。
 * 无事务上下文（如注销编排）立即上报；远端失败由客户端 fail-soft 处理。
 */
@Component
public class UserAuditRecorder {

    private final UserAuditClient client;

    public UserAuditRecorder(UserAuditClient client) {
        this.client = client;
    }

    public void record(UserAuditEventDTO event) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    client.record(event);
                }
            });
            return;
        }
        client.record(event);
    }
}
