package com.typinggame.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 认证过滤器契约：只接受 access 且未吊销的令牌；改密/MFA 受限状态仅放行白名单端点。
 */
class JwtAuthenticationFilterTest {

    private JwtTokenProvider jwtTokenProvider;
    private TokenRevocationService tokenRevocationService;
    private JwtAuthenticationFilter filter;
    private HttpServletResponse response;
    private FilterChain chain;

    @BeforeEach
    void setUp() {
        jwtTokenProvider = mock(JwtTokenProvider.class);
        tokenRevocationService = mock(TokenRevocationService.class);
        filter = new JwtAuthenticationFilter(jwtTokenProvider, tokenRevocationService);
        response = mock(HttpServletResponse.class);
        chain = mock(FilterChain.class);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void skipsWhenAuthorizationIsMissingOrNotBearer() throws Exception {
        HttpServletRequest missing = mock(HttpServletRequest.class);
        when(missing.getHeader("Authorization")).thenReturn(null);
        HttpServletRequest basic = mock(HttpServletRequest.class);
        when(basic.getHeader("Authorization")).thenReturn("Basic abc");

        filter.doFilterInternal(missing, response, chain);
        filter.doFilterInternal(basic, response, chain);

        verify(chain).doFilter(missing, response);
        verify(chain).doFilter(basic, response);
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authentication).isNull();
    }

    @Test
    void authenticatesValidAccessToken() throws Exception {
        HttpServletRequest request = bearerRequest("jwt", "GET", "/api/v1/game/start");
        stubToken("jwt", 3, "user", false, false);
        when(tokenRevocationService.isUserRevoked(3)).thenReturn(false);

        filter.doFilterInternal(request, response, chain);

        verify(chain).doFilter(request, response);
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authentication).isNotNull();
        assertThat(authentication.getPrincipal()).isEqualTo("3");
        assertThat(authorities()).containsExactly("ROLE_USER");
    }

    @Test
    void addsCoarseAdminRoleForDomainAdmins() throws Exception {
        HttpServletRequest request = bearerRequest("jwt", "GET", "/api/v1/internal/admin/metrics");
        stubToken("jwt", 8, "platform_admin", false, false);
        when(tokenRevocationService.isUserRevoked(8)).thenReturn(false);

        filter.doFilterInternal(request, response, chain);

        assertThat(authorities()).containsExactlyInAnyOrder("ROLE_PLATFORM_ADMIN", "ROLE_ADMIN");
    }

    @Test
    void ignoresRevokedAndNonAccessTokens() throws Exception {
        HttpServletRequest revoked = bearerRequest("jwt", "GET", "/api/v1/game/start");
        when(jwtTokenProvider.validateToken("jwt")).thenReturn(true);
        when(jwtTokenProvider.getTokenType("jwt")).thenReturn("access");
        when(tokenRevocationService.isRevoked("jwt")).thenReturn(true);

        HttpServletRequest refresh = bearerRequest("refresh", "GET", "/api/v1/game/start");
        when(jwtTokenProvider.validateToken("refresh")).thenReturn(true);
        when(jwtTokenProvider.getTokenType("refresh")).thenReturn("refresh");

        filter.doFilterInternal(revoked, response, chain);
        filter.doFilterInternal(refresh, response, chain);

        verify(chain).doFilter(revoked, response);
        verify(chain).doFilter(refresh, response);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void ignoresTokensOfRevokedUsers() throws Exception {
        HttpServletRequest request = bearerRequest("jwt", "GET", "/api/v1/game/start");
        when(jwtTokenProvider.validateToken("jwt")).thenReturn(true);
        when(jwtTokenProvider.getTokenType("jwt")).thenReturn("access");
        when(tokenRevocationService.isRevoked("jwt")).thenReturn(false);
        when(jwtTokenProvider.getUserIdFromToken("jwt")).thenReturn(4);
        when(tokenRevocationService.isUserRevoked(4)).thenReturn(true);

        filter.doFilterInternal(request, response, chain);

        verify(chain).doFilter(request, response);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void blocksBusinessPathsWhilePasswordChangeRequired() throws Exception {
        HttpServletRequest request = bearerRequest("jwt", "GET", "/api/v1/game/start");
        stubToken("jwt", 5, "user", true, false);
        when(tokenRevocationService.isUserRevoked(5)).thenReturn(false);
        StringWriter body = captureWriter();

        filter.doFilterInternal(request, response, chain);

        verify(chain, never()).doFilter(request, response);
        verify(response).setStatus(HttpServletResponse.SC_FORBIDDEN);
        assertThat(body.toString()).contains("首次登录需修改初始密码");
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void allowsPasswordChangeWhitelistOptionsAndActuator() throws Exception {
        stubToken("jwt", 5, "user", true, false);
        when(tokenRevocationService.isUserRevoked(5)).thenReturn(false);
        HttpServletRequest self = bearerRequest("jwt", "GET", "/api/v1/auth/me");
        HttpServletRequest options = bearerRequest("jwt", "OPTIONS", null);
        HttpServletRequest actuator = bearerRequest("jwt", "GET", "/actuator/health");

        filter.doFilterInternal(self, response, chain);
        filter.doFilterInternal(options, response, chain);
        filter.doFilterInternal(actuator, response, chain);

        verify(chain).doFilter(self, response);
        verify(chain).doFilter(options, response);
        verify(chain).doFilter(actuator, response);
    }

    @Test
    void blocksBusinessPathsWhileMfaEnrollmentRequired() throws Exception {
        HttpServletRequest request = bearerRequest("jwt", "GET", "/api/v1/chat/friends");
        stubToken("jwt", 6, "admin", false, true);
        when(tokenRevocationService.isUserRevoked(6)).thenReturn(false);
        StringWriter body = captureWriter();

        filter.doFilterInternal(request, response, chain);

        verify(chain, never()).doFilter(request, response);
        assertThat(body.toString()).contains("请先启用双因素认证");
    }

    @Test
    void allowsMfaSetupPaths() throws Exception {
        HttpServletRequest request = bearerRequest("jwt", "POST", "/api/v1/auth/mfa/setup");
        stubToken("jwt", 6, "admin", false, true);
        when(tokenRevocationService.isUserRevoked(6)).thenReturn(false);

        filter.doFilterInternal(request, response, chain);

        verify(chain).doFilter(request, response);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
    }

    @Test
    void deniesPasswordChangeWhenServletPathIsNull() throws Exception {
        HttpServletRequest request = bearerRequest("jwt", "GET", null);
        stubToken("jwt", 5, "user", true, false);
        when(tokenRevocationService.isUserRevoked(5)).thenReturn(false);
        captureWriter();

        filter.doFilterInternal(request, response, chain);

        verify(chain, never()).doFilter(request, response);
        verify(response).setStatus(HttpServletResponse.SC_FORBIDDEN);
    }

    @Test
    void allowsMfaEnrollmentOptionsAndRejectsNullServletPath() throws Exception {
        stubToken("jwt", 6, "admin", false, true);
        when(tokenRevocationService.isUserRevoked(6)).thenReturn(false);
        HttpServletRequest options = bearerRequest("jwt", "OPTIONS", "/api/v1/chat/friends");
        HttpServletRequest nullPath = bearerRequest("jwt", "GET", null);
        captureWriter();

        filter.doFilterInternal(options, response, chain);
        filter.doFilterInternal(nullPath, response, chain);

        verify(chain).doFilter(options, response);
        verify(chain, never()).doFilter(nullPath, response);
        verify(response).setStatus(HttpServletResponse.SC_FORBIDDEN);
    }

    @Test
    void providerFailureDoesNotBreakRequestChain() throws Exception {
        HttpServletRequest request = bearerRequest("boom", "GET", "/api/v1/game/start");
        when(jwtTokenProvider.validateToken("boom")).thenThrow(new IllegalStateException("bad token"));

        filter.doFilterInternal(request, response, chain);

        verify(chain).doFilter(request, response);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    private void stubToken(String token, int userId, String role,
                           boolean passwordChangeRequired, boolean mfaRequired) {
        when(jwtTokenProvider.validateToken(token)).thenReturn(true);
        when(jwtTokenProvider.getTokenType(token)).thenReturn("access");
        when(tokenRevocationService.isRevoked(token)).thenReturn(false);
        when(jwtTokenProvider.getUserIdFromToken(token)).thenReturn(userId);
        when(jwtTokenProvider.getRoleFromToken(token)).thenReturn(role);
        when(jwtTokenProvider.isPasswordChangeRequired(token)).thenReturn(passwordChangeRequired);
        when(jwtTokenProvider.isMfaEnrollmentRequired(token)).thenReturn(mfaRequired);
    }

    private HttpServletRequest bearerRequest(String token, String method, String path) {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token);
        when(request.getMethod()).thenReturn(method);
        when(request.getServletPath()).thenReturn(path);
        return request;
    }

    private StringWriter captureWriter() throws Exception {
        StringWriter writer = new StringWriter();
        when(response.getWriter()).thenReturn(new PrintWriter(writer));
        return writer;
    }

    private List<String> authorities() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
    }
}
