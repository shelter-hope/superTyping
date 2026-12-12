package com.typinggame.admin.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.admin.support.security.AdminDomainPolicy;
import com.typinggame.admin.support.security.AdminPermission;
import com.typinggame.admin.support.security.AdminRolePermissions;
import com.typinggame.vo.ResultMessage;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 后台准入拦截器：对 /api/v1/admin/** 统一做「角色 → 权限点」校验。
 *
 * <p>为什么放在拦截器：后台既有本地接口（概览/操作日志）又有通用代理，逐 Controller 判断会漏；
 * 拦截器覆盖全部当前与后续端点，策略本身仍在 {@link AdminDomainPolicy}#isAllowed（纯函数、可单测）。
 *
 * <p>前置条件：SecurityConfig 已要求 ROLE_ADMIN，本拦截器只处理「已有后台身份、但权限点不足」的 403；
 * OPTIONS 预检直接放行，避免 CORS 预检被误拦。
 */
@Component
public class AdminDomainInterceptor implements HandlerInterceptor {

    private static final String ADMIN_PREFIX = "/api/v1/admin";

    private final ObjectMapper objectMapper;

    public AdminDomainInterceptor(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String adminPath = adminPath(request);
        Set<String> authorities = currentAuthorities();
        if (AdminDomainPolicy.isAllowed(adminPath, request.getMethod(), authorities)) {
            return true;
        }
        AdminPermission required = AdminDomainPolicy.requiredPermission(adminPath, request.getMethod());
        boolean missingWritePermission = required != null
                && !AdminDomainPolicy.isReadMethod(request.getMethod())
                && AdminRolePermissions.of(authorities).contains(
                        AdminDomainPolicy.requiredPermission(adminPath, "GET"));
        String message;
        if (AdminDomainPolicy.requiresSuperAdmin(adminPath, request.getMethod())) {
            message = "只有超级管理员可以分配角色或签发 API Key";
        } else if (missingWritePermission) {
            message = "当前角色为只读，无权执行该操作";
        } else {
            message = "当前角色无权访问「" + AdminDomainPolicy.domainOf(adminPath).label() + "」分区";
        }
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), ResultMessage.error(403, message));
        return false;
    }

    /** 去掉 context-path 与 /api/v1/admin 前缀，得到相对后台路径（策略表以此为准）。 */
    private static String adminPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        String path = contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)
                ? uri.substring(contextPath.length())
                : uri;
        if (path.startsWith(ADMIN_PREFIX)) {
            path = path.substring(ADMIN_PREFIX.length());
        }
        return path.isEmpty() ? "/" : path;
    }

    private static Set<String> currentAuthorities() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getAuthorities() == null) {
            return Set.of();
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
    }
}
