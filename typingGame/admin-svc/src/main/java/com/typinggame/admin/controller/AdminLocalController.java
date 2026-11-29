package com.typinggame.admin.controller;

import com.typinggame.admin.service.OperationLogService;
import com.typinggame.admin.support.client.AdminOverviewClient;
import com.typinggame.vo.ResultMessage;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * admin-svc 本地接口（不转发）：数据概览、操作日志；路径比代理 /** 更具体，优先匹配。
 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminLocalController {

    private static final Map<String, String> OVERVIEW_SOURCES = Map.of(
            "users", "user-svc",
            "game", "game-core-svc",
            "chat", "chat-svc",
            "dictionaries", "dict-svc");

    private final AdminOverviewClient overviewClient;
    private final OperationLogService operationLogService;

    public AdminLocalController(AdminOverviewClient overviewClient, OperationLogService operationLogService) {
        this.overviewClient = overviewClient;
        this.operationLogService = operationLogService;
    }

    /** 汇总各服务统计；某段不可用时为 null，不影响其他段。 */
    @GetMapping("/overview")
    public ResponseEntity<ResultMessage<Map<String, Object>>> overview(HttpServletRequest request) {
        HttpHeaders headers = new HttpHeaders();
        String auth = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (auth != null) {
            headers.set(HttpHeaders.AUTHORIZATION, auth);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        OVERVIEW_SOURCES.forEach((section, service) -> result.put(
                section,
                overviewClient.fetchSection(section, service, AdminRoutes.contextPath(service), headers)));
        return ResponseEntity.ok(ResultMessage.success(result));
    }

    @GetMapping("/operation-logs")
    public ResponseEntity<ResultMessage<Map<String, Object>>> operationLogs(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) Integer operatorId,
            @RequestParam(required = false) String method,
            @RequestParam(required = false) String path,
            @RequestParam(required = false) Boolean success) {
        return ResponseEntity.ok(ResultMessage.success(
                operationLogService.list(page, pageSize, operatorId, method, path, success)));
    }
}
