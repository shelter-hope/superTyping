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
 * 强制改密过滤器契约测试：带 mustChangePassword 标记的令牌只能访问改密白名单，
 * 业务端点必须 403 且不进入后续过滤链；普通令牌与 OPTIONS 预检不受影响。
 */
class JwtAuthenticationFilterPasswordChangeTest {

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
    void blocksBusinessEndpointWhenPasswordChangeRequired() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/v1/game/records",
                provider.generateToken(5, "user", true));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString().contains("首次登录需修改初始密码"));
        verify(chain, never()).doFilter(any(), any());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void allowsWhitelistedChangePasswordEndpoint() throws Exception {
        MockHttpServletRequest request = request("POST", "/api/v1/auth/change-password",
                provider.generateToken(5, "user", true));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        assertEquals(200, response.getStatus());
    }

    @Test
    void allowsNormalTokenOnBusinessEndpoint() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/v1/game/records",
                provider.generateToken(5, "user", false));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        assertEquals(200, response.getStatus());
    }

    @Test
    void allowsOptionsPreflightEvenWithFlag() throws Exception {
        MockHttpServletRequest request = request("OPTIONS", "/api/v1/game/records",
                provider.generateToken(5, "user", true));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    private MockHttpServletRequest request(String method, String path, String token) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setServletPath(path);
        request.addHeader("Authorization", "Bearer " + token);
        return request;
    }
}
