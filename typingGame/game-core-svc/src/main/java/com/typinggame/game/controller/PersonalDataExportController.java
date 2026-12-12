package com.typinggame.game.controller;

import com.typinggame.game.service.PersonalDataExportService;
import com.typinggame.game.support.client.UserAuditClient;
import com.typinggame.dto.audit.UserAuditAction;
import com.typinggame.dto.audit.UserAuditEventDTO;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * 个人训练数据导出（需登录）：强制以当前登录用户为导出主体，不接受请求参数指定他人。
 * 返回附件下载，JSON 为完整结构，CSV 为对局明细；导出动作上报统一审计（fail-soft）。
 */
@Tag(name = "export", description = "个人数据导出")
@RestController
@RequestMapping("/api/v1/export")
public class PersonalDataExportController {

    private final PersonalDataExportService personalDataExportService;
    private final UserAuditClient userAuditClient;

    public PersonalDataExportController(PersonalDataExportService personalDataExportService,
                                        UserAuditClient userAuditClient) {
        this.personalDataExportService = personalDataExportService;
        this.userAuditClient = userAuditClient;
    }

    @GetMapping("/my-data")
    public ResponseEntity<byte[]> exportMyData(
            @RequestParam(name = "format", defaultValue = "json") String format) {
        Integer userId = currentUserId();
        PersonalDataExportService.ExportFile file = personalDataExportService.export(userId, format);
        // 审计只记录格式与字节数，不落导出内容；失败不影响下载
        userAuditClient.record(new UserAuditEventDTO(userId, UserAuditAction.DATA_EXPORT,
                "format=" + format + ", bytes=" + file.content().length, true));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(file.filename(), StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .body(file.content());
    }

    /** 导出主体只能来自认证上下文，避免按 userId 越权导出他人数据。 */
    private Integer currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null) {
            throw new AccessDeniedException("未获取到登录用户");
        }
        try {
            return Integer.parseInt(authentication.getName());
        } catch (NumberFormatException e) {
            throw new AccessDeniedException("登录状态异常");
        }
    }
}
