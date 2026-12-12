package com.typinggame.game.controller;

import com.typinggame.dto.audit.UserAuditAction;
import com.typinggame.dto.audit.UserAuditEventDTO;
import com.typinggame.game.service.PersonalDataExportService;
import com.typinggame.game.support.client.UserAuditClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 个人数据导出入口契约：导出主体只取登录态、附件头正确、导出动作上报审计。
 */
class PersonalDataExportControllerTest {

    private static final Integer SELF_ID = 42;

    private final PersonalDataExportService personalDataExportService = mock(PersonalDataExportService.class);
    private final UserAuditClient userAuditClient = mock(UserAuditClient.class);
    private PersonalDataExportController controller;

    @BeforeEach
    void setUp() {
        controller = new PersonalDataExportController(personalDataExportService, userAuditClient);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(String.valueOf(SELF_ID), null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void exportReturnsAttachmentAndRecordsAudit() {
        byte[] content = "{\"a\":1}".getBytes(StandardCharsets.UTF_8);
        when(personalDataExportService.export(SELF_ID, "json"))
                .thenReturn(new PersonalDataExportService.ExportFile(content, "application/json", "my-data.json"));

        ResponseEntity<byte[]> response = controller.exportMyData("json");

        assertEquals(MediaType.APPLICATION_JSON, response.getHeaders().getContentType());
        String disposition = response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION);
        assertTrue(disposition.startsWith("attachment"));
        assertTrue(disposition.contains("my-data.json"));
        assertArrayEquals(content, response.getBody());

        ArgumentCaptor<UserAuditEventDTO> event = ArgumentCaptor.forClass(UserAuditEventDTO.class);
        verify(userAuditClient).record(event.capture());
        // 审计只记录格式与字节数，不含导出内容
        assertEquals(SELF_ID, event.getValue().getUserId());
        assertEquals(UserAuditAction.DATA_EXPORT, event.getValue().getAction());
        assertEquals("format=json, bytes=" + content.length, event.getValue().getDetail());
        assertTrue(event.getValue().getSuccess());
    }

    @Test
    void missingAuthenticationIsDenied() {
        SecurityContextHolder.clearContext();

        assertThrows(AccessDeniedException.class, () -> controller.exportMyData("json"));
        verifyNoInteractions(personalDataExportService);
    }

    @Test
    void nonNumericPrincipalIsDenied() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("anonymous", null, List.of()));

        AccessDeniedException error = assertThrows(AccessDeniedException.class,
                () -> controller.exportMyData("csv"));
        assertEquals("登录状态异常", error.getMessage());
        verifyNoInteractions(personalDataExportService);
    }
}
