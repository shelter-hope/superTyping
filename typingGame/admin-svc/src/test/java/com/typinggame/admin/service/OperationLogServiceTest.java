package com.typinggame.admin.service;

import com.typinggame.admin.entity.AdminOperationLog;
import com.typinggame.admin.repository.AdminOperationLogRepository;
import com.typinggame.dto.audit.UserAuditAction;
import com.typinggame.dto.audit.UserAuditEventDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageRequest;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OperationLogServiceTest {

    private AdminOperationLogRepository repository;
    private OperationLogService service;

    @BeforeEach
    void setUp() {
        repository = mock(AdminOperationLogRepository.class);
        service = new OperationLogService(repository);
    }

    private AdminOperationLog saved() {
        ArgumentCaptor<AdminOperationLog> captor = ArgumentCaptor.forClass(AdminOperationLog.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void truncatesLongBodyAndMarksSuccess() {
        String body = "x".repeat(OperationLogService.MAX_BODY + 500);

        service.record(1, "PATCH", "/api/v1/admin/users/2/status", null, body, 200, "127.0.0.1", 12);

        AdminOperationLog log = saved();
        assertEquals(OperationLogService.MAX_BODY, log.getRequestBody().length());
        assertTrue(log.getSuccess());
        assertEquals(1, log.getOperatorId());
    }

    @Test
    void failedResponseIsRecordedAsFailure() {
        service.record(1, "DELETE", "/api/v1/admin/config-templates/9", null, null, 404, null, 3);

        assertFalse(saved().getSuccess());
    }

    @Test
    void redactsSensitiveJsonFieldsBeforePersisting() {
        String body = "{\"username\":\"admin\",\"password\":\"admin123\",\"newPassword\":\"x\",\"token\":\"abc.def\"}";

        service.record(1, "POST", "/api/v1/admin/users", null, body, 200, "127.0.0.1", 8);

        String stored = saved().getRequestBody();
        assertFalse(stored.contains("admin123"));
        assertFalse(stored.contains("abc.def"));
        assertTrue(stored.contains("\"username\":\"admin\""));
        assertTrue(stored.contains("\"password\":\"***\""));
    }

    @Test
    void redactsSensitiveQueryParamsBeforePersisting() {
        service.record(1, "POST", "/api/v1/admin/remote/apps", "token=secret-token&page=1", "{}", 200, null, 5);

        String query = saved().getQueryString();
        assertFalse(query.contains("secret-token"));
        assertEquals("token=***&page=1", query);
    }

    @Test
    void repositoryErrorDoesNotPropagate() {
        when(repository.save(any())).thenThrow(new IllegalStateException("db down"));

        assertDoesNotThrow(() -> service.record(1, "POST", "/x", null, "{}", 200, null, 1));
    }

    @Test
    void recordsUserSensitiveActionAsAuditEntry() {
        boolean result = service.recordUserEvent(new UserAuditEventDTO(
                7, UserAuditAction.DATA_EXPORT, "format=csv, bytes=42", true));

        assertTrue(result);
        AdminOperationLog log = saved();
        assertEquals(OperationLogService.USER_AUDIT_METHOD, log.getMethod());
        assertEquals("user:DATA_EXPORT", log.getPath());
        assertEquals(7, log.getOperatorId());
        assertTrue(log.getSuccess());
        assertEquals(200, log.getResponseStatus());
    }

    @Test
    void marksFailedUserSensitiveActionAsFailure() {
        service.recordUserEvent(new UserAuditEventDTO(
                7, UserAuditAction.ACCOUNT_DELETE, "远端清理失败: chat-svc", false));

        AdminOperationLog log = saved();
        assertFalse(log.getSuccess());
        assertEquals(500, log.getResponseStatus());
    }

    @Test
    void ignoresIncompleteUserAuditEvent() {
        assertFalse(service.recordUserEvent(null));
        assertFalse(service.recordUserEvent(new UserAuditEventDTO()));

        verifyNoInteractions(repository);
    }

    @Test
    void userAuditRepositoryErrorDoesNotPropagate() {
        when(repository.save(any())).thenThrow(new IllegalStateException("db down"));

        assertFalse(service.recordUserEvent(new UserAuditEventDTO(
                7, UserAuditAction.PASSWORD_CHANGE, "修改密码成功", true)));
    }

    @Test
    void listNormalizesFiltersAndClampsPaging() {
        when(repository.findAll(any(org.springframework.data.jpa.domain.Specification.class),
                any(PageRequest.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(java.util.List.of()));

        java.util.Map<String, Object> result = service.list(0, 999, 7, "get", "/api/v1/admin/users", true);

        ArgumentCaptor<PageRequest> pageable = ArgumentCaptor.forClass(PageRequest.class);
        verify(repository).findAll(any(org.springframework.data.jpa.domain.Specification.class),
                pageable.capture());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(200, pageable.getValue().getPageSize());
        assertEquals("id: DESC", pageable.getValue().getSort().toString());
        assertTrue(((java.util.List<?>) result.get("items")).isEmpty());
    }
}
