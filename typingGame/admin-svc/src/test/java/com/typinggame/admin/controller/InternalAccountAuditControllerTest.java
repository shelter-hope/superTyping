package com.typinggame.admin.controller;

import com.typinggame.admin.service.AccountDataDeletionService;
import com.typinggame.admin.service.OperationLogService;
import com.typinggame.dto.audit.UserAuditAction;
import com.typinggame.dto.audit.UserAuditEventDTO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 服务间内部写入口：注销清理与用户审计都只返回布尔，失败不抛错，避免拖断调用方主流程。
 */
class InternalAccountAuditControllerTest {

    private final AccountDataDeletionService deletionService = mock(AccountDataDeletionService.class);
    private final OperationLogService operationLogService = mock(OperationLogService.class);

    @Test
    void accountDeletionReturnsServiceResult() {
        when(deletionService.deleteUserData(7)).thenReturn(true);

        assertEquals(true, new InternalAccountController(deletionService)
                .deleteAccountData(7).getBody().getData());
        verify(deletionService).deleteUserData(7);
    }

    @Test
    void auditRecordReturnsBoolean() {
        UserAuditEventDTO event = new UserAuditEventDTO(7, UserAuditAction.PASSWORD_CHANGE, "ok", true);
        when(operationLogService.recordUserEvent(event)).thenReturn(true);

        assertEquals(true, new InternalAuditController(operationLogService).record(event).getBody().getData());
    }
}
