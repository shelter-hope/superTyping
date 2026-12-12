package com.typinggame.auth.security;

import com.typinggame.common.security.JwtAuthenticationFilter;
import com.typinggame.common.security.JwtTokenProvider;
import com.typinggame.common.security.TokenRevocationService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 强制启用 MFA 的过滤器契约：带 mfaEnrollmentRequired 标记的令牌只能访问绑定流程与账号自助端点，
 * 业务接口必须 403；挑战令牌（mfa_challenge）不能作为 access token 通过认证。
 */
class JwtAuthenticationFilterMfaEnrollmentTest {

    private static final String SECRET = "H5FQLg1tDHnqxGXoNhAKDvSwQfkQLDa4W+I72dPruXE=";

    private JwtTokenProvider provider;
    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        provider = new JwtTokenProvider();
        ReflectionTestUtils.setField(provider, "jwtSecret", SECRET);
        ReflectionTestUtils.setField(provider, "jwtExpiration", 86400000L);
        ReflectionTestUtils.setField(provider, "jwtRefreshExpiration", 604800000L);

        TokenRevocationService revocationService = mock(TokenRevocationService.class);
        when(revocationService.isRevoked(anyString())).thenReturn(false);
        filter = new JwtAuthenticationFilter(provider, revocationService);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void blocksBusinessEndpointWhenMfaEnrollmentRequired() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/v1/game/records",
                provider.generateToken(5, "platform_admin", false, true));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString().contains("请先启用双因素认证"));
        verify(chain, never()).doFilter(any(), any());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void allowsMfaSetupEndpoint() throws Exception {
        MockHttpServletRequest request = request("POST", "/api/v1/auth/mfa/setup",
                provider.generateToken(5, "platform_admin", false, true));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        assertEquals(200, response.getStatus());
    }

    @Test
    void normalTokenStillAllowedWhenMfaNotRequired() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/v1/game/records",
                provider.generateToken(5, "user", false, false));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        assertEquals(200, response.getStatus());
    }

    @Test
    void challengeTokenIsNotAcceptedAsAccessToken() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/v1/game/records",
                provider.generateMfaChallengeToken(5, "alice", 300_000L));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    private MockHttpServletRequest request(String method, String path, String token) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setServletPath(path);
        request.addHeader("Authorization", "Bearer " + token);
        return request;
    }
}
