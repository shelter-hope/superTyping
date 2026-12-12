package com.typinggame.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    /**
     * 强制改密期间的放行端点：只允许改密本身、登出、读取当前账号与刷新令牌。
     * 刷新必须放行，否则前端拿不到最新标记；改密成功后重新登录即换发无标记令牌。
     */
    private static final Set<String> PASSWORD_CHANGE_ALLOWED_PATHS = Set.of(
            "/api/v1/auth/change-password",
            "/api/v1/auth/logout",
            "/api/v1/auth/me",
            "/api/v1/auth/refresh");

    private static final String PASSWORD_CHANGE_REQUIRED_BODY =
            "{\"code\":403,\"msg\":\"首次登录需修改初始密码\",\"data\":null}";

    /**
     * 强制启用 MFA 期间的放行端点：只允许绑定/停用 MFA、改密、登出、读取当前账号与刷新。
     * 其他业务接口一律 403，直到用户完成绑定后重新登录换发无标记令牌。
     */
    private static final Set<String> MFA_ENROLLMENT_ALLOWED_PATHS = Set.of(
            "/api/v1/auth/mfa/status",
            "/api/v1/auth/mfa/setup",
            "/api/v1/auth/mfa/enable",
            "/api/v1/auth/mfa/disable",
            "/api/v1/auth/change-password",
            "/api/v1/auth/logout",
            "/api/v1/auth/me",
            "/api/v1/auth/refresh");

    private static final String MFA_ENROLLMENT_REQUIRED_BODY =
            "{\"code\":403,\"msg\":\"请先启用双因素认证\",\"data\":null}";

    private final JwtTokenProvider jwtTokenProvider;
    private final TokenRevocationService tokenRevocationService;

    public JwtAuthenticationFilter(JwtTokenProvider jwtTokenProvider, TokenRevocationService tokenRevocationService) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.tokenRevocationService = tokenRevocationService;
    }

    private String getJwtFromRequest(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        try {
            String jwt = getJwtFromRequest(request);

            if (StringUtils.hasText(jwt)
                    && jwtTokenProvider.validateToken(jwt)
                    && "access".equals(jwtTokenProvider.getTokenType(jwt))
                    && !tokenRevocationService.isRevoked(jwt)) {
                Integer userId = jwtTokenProvider.getUserIdFromToken(jwt);
                // 账号注销后的旧令牌未逐条吊销，这里按 userId 统一拒绝
                if (tokenRevocationService.isUserRevoked(userId)) {
                    filterChain.doFilter(request, response);
                    return;
                }
                String role = jwtTokenProvider.getRoleFromToken(jwt);

                UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                        String.valueOf(userId), null, authoritiesFor(role));

                SecurityContextHolder.getContext().setAuthentication(authentication);

                // 首次登录强制改密：带标记的令牌只放行改密相关端点，其余请求统一 403，
                // 防止前端绕过后直接调用业务接口（前端提示仅为引导，后端拦截才是最终约束）。
                if (jwtTokenProvider.isPasswordChangeRequired(jwt) && !isPasswordChangeAllowed(request)) {
                    SecurityContextHolder.clearContext();
                    writePasswordChangeRequired(response);
                    return;
                }

                // 角色要求 MFA 但尚未绑定：只放行绑定流程与账号自助端点，业务接口 403
                if (jwtTokenProvider.isMfaEnrollmentRequired(jwt) && !isMfaEnrollmentAllowed(request)) {
                    SecurityContextHolder.clearContext();
                    writeMfaEnrollmentRequired(response);
                    return;
                }
            }
        } catch (Exception ex) {
            logger.error("无法设置用户认证: {}", ex);
        }

        filterChain.doFilter(request, response);
    }

    /** 强制改密期间的放行判定：OPTIONS 预检、actuator 探活与认证白名单端点。 */
    private boolean isPasswordChangeAllowed(HttpServletRequest request) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = request.getServletPath();
        if (path == null) {
            return false;
        }
        return path.startsWith("/actuator") || PASSWORD_CHANGE_ALLOWED_PATHS.contains(path);
    }

    private void writePasswordChangeRequired(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(PASSWORD_CHANGE_REQUIRED_BODY);
    }

    /** 强制启用 MFA 期间的放行判定：OPTIONS 预检、actuator 探活与 MFA 绑定白名单端点。 */
    private boolean isMfaEnrollmentAllowed(HttpServletRequest request) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = request.getServletPath();
        if (path == null) {
            return false;
        }
        return path.startsWith("/actuator") || MFA_ENROLLMENT_ALLOWED_PATHS.contains(path);
    }

    private void writeMfaEnrollmentRequired(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(MFA_ENROLLMENT_REQUIRED_BODY);
    }

    /**
     * 角色 → authorities：始终保留精确角色（ROLE_PLATFORM_ADMIN 等），三域管理员同时补 ROLE_ADMIN。
     *
     * <p>为什么补 ROLE_ADMIN：下游服务 `/api/v1/internal/admin/**` 仍按粗粒度 ROLE_ADMIN 放行，
     * 而网关对含 `/internal/` 的路径一律 404，细粒度分区校验集中在唯一外部入口 admin-svc。
     * admin-svc 会先看是否有 `*_ADMIN` 精确角色，有则按分区受限，不会把三域管理员当成超级管理员。
     */
    private static List<GrantedAuthority> authoritiesFor(String role) {
        String authority = "ROLE_" + role.toUpperCase(Locale.ROOT);
        List<GrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority(authority));
        if (!"ROLE_USER".equals(authority) && !"ROLE_ADMIN".equals(authority)) {
            authorities.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
        }
        return authorities;
    }
}
