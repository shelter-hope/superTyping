package com.typinggame.admin.controller;

import com.typinggame.admin.service.OperationLogService;
import com.typinggame.dto.audit.UserAuditEventDTO;
import com.typinggame.vo.ResultMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 服务间用户审计入口：仅 auth-svc / game-core-svc 在改密、注销、导出后调用。
 * 网关对含 /internal/ 的路径统一 404；写失败返回 false 而不抛错，避免影响调用方主流程。
 */
@RestController
@RequestMapping("/api/v1/internal/audit")
public class InternalAuditController {

    private final OperationLogService operationLogService;

    public InternalAuditController(OperationLogService operationLogService) {
        this.operationLogService = operationLogService;
    }

    @PostMapping("/events")
    public ResponseEntity<ResultMessage<Boolean>> record(@RequestBody UserAuditEventDTO event) {
        return ResponseEntity.ok(ResultMessage.success(operationLogService.recordUserEvent(event)));
    }
}
