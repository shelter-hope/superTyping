package com.typinggame.admin.controller;

import com.typinggame.admin.service.OperationLogService;
import com.typinggame.admin.support.client.AdminProxyClient;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;

/**
 * 管理端 HTTP 代理：按 AdminRoutes 转发到各服务 `/internal/admin`，并记录写操作日志。
 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminProxyController {

    private final AdminProxyClient proxyClient;
    private final OperationLogService operationLogService;

    public AdminProxyController(AdminProxyClient proxyClient, OperationLogService operationLogService) {
        this.proxyClient = proxyClient;
        this.operationLogService = operationLogService;
    }

    @RequestMapping("/**")
    public ResponseEntity<String> proxy(HttpServletRequest request) throws IOException {
        long start = System.currentTimeMillis();
        String path = request.getRequestURI();
        String adminPrefix = request.getContextPath() + "/api/v1/admin";
        String adminPath = path.startsWith(adminPrefix) ? path.substring(adminPrefix.length()) : path;
        if (adminPath.isEmpty()) {
            adminPath = "/";
        }

        String target = AdminRoutes.resolveTargetService(adminPath);
        String query = request.getQueryString();
        String url = "http://" + target + AdminRoutes.contextPath(target) + "/api/v1/internal/admin" + adminPath
                + (query == null ? "" : "?" + query);

        HttpHeaders headers = new HttpHeaders();
        Enumeration<String> names = request.getHeaderNames();
        while (names.hasMoreElements()) {
            String name = names.nextElement();
            if (!"host".equalsIgnoreCase(name) && !"content-length".equalsIgnoreCase(name)) {
                headers.add(name, request.getHeader(name));
            }
        }
        String body = StreamUtils.copyToString(request.getInputStream(), StandardCharsets.UTF_8);
        HttpMethod method = HttpMethod.valueOf(request.getMethod());

        ResponseEntity<String> response = proxyClient.exchange(url, method, headers, body);

        if (method != HttpMethod.GET && method != HttpMethod.OPTIONS && method != HttpMethod.HEAD) {
            operationLogService.record(currentUserId(), method.name(), "/api/v1/admin" + adminPath, query, body,
                    response.getStatusCode().value(), clientIp(request), System.currentTimeMillis() - start);
        }
        return ResponseEntity.status(response.getStatusCode())
                .contentType(MediaType.APPLICATION_JSON)
                .body(response.getBody());
    }

    private static Integer currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return null;
        }
        try {
            return Integer.parseInt(auth.getName());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
