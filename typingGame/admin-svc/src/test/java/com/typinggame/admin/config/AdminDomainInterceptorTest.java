package com.typinggame.admin.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 后台准入拦截器：OPTIONS 放行、角色权限点落地为 403 文案、context-path 与前缀剥离。
 */
class AdminDomainInterceptorTest {

    private final AdminDomainInterceptor interceptor = new AdminDomainInterceptor(new ObjectMapper());

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void optionsPreflightBypassesPolicy() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/api/v1/admin/users");

        assertThat(interceptor.preHandle(request, new MockHttpServletResponse(), new Object())).isTrue();
    }

    @Test
    void allowsAuthorizedRoleAndStripsContextPath() throws Exception {
        authenticate("ROLE_ADMIN", "ROLE_PLATFORM_ADMIN");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/admin-svc/api/v1/admin/users");
        request.setContextPath("/admin-svc");

        assertThat(interceptor.preHandle(request, new MockHttpServletResponse(), new Object())).isTrue();
    }

    @Test
    void treatsBareAdminPrefixAsRootAndAllowsPlatformRead() throws Exception {
        authenticate("ROLE_ADMIN", "ROLE_PLATFORM_ADMIN");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/admin");

        assertThat(interceptor.preHandle(request, new MockHttpServletResponse(), new Object())).isTrue();
    }

    @Test
    void rejectsCrossDomainAccessWithDomainMessage() throws Exception {
        authenticate("ROLE_ADMIN", "ROLE_CONTENT_ADMIN");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/admin/users");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(interceptor.preHandle(request, response, new Object())).isFalse();
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentType()).startsWith(MediaType.APPLICATION_JSON_VALUE);
        assertThat(response.getContentAsString()).contains("\"code\":403").contains("无权访问");
    }

    @Test
    void explainsReadOnlyRoleWhenWriteIsDenied() throws Exception {
        authenticate("ROLE_ADMIN", "ROLE_SUPPORT");
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/admin/users/12/status");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(interceptor.preHandle(request, response, new Object())).isFalse();
        assertThat(response.getContentAsString()).contains("当前角色为只读");
    }

    @Test
    void explainsSuperAdminOnlyOperations() throws Exception {
        authenticate("ROLE_ADMIN", "ROLE_PLATFORM_ADMIN");
        MockHttpServletRequest request = new MockHttpServletRequest("PATCH", "/api/v1/admin/users/12/role");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(interceptor.preHandle(request, response, new Object())).isFalse();
        assertThat(response.getContentAsString()).contains("只有超级管理员");
    }

    @Test
    void failsClosedWithoutAuthentication() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/admin/users");

        assertThat(interceptor.preHandle(request, new MockHttpServletResponse(), new Object())).isFalse();
    }

    @Test
    void failsClosedWhenAuthoritiesAreNull() throws Exception {
        Authentication authentication = mock(Authentication.class);
        when(authentication.getAuthorities()).thenReturn(null);
        SecurityContextHolder.getContext().setAuthentication(authentication);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/admin/users");

        assertThat(interceptor.preHandle(request, new MockHttpServletResponse(), new Object())).isFalse();
    }

    @Test
    void nonAdminUriFallsBackToPlatformPolicy() throws Exception {
        authenticate("ROLE_ADMIN");
        MockHttpServletRequest allowed = new MockHttpServletRequest("GET", "/actuator/health");
        assertThat(interceptor.preHandle(allowed, new MockHttpServletResponse(), new Object())).isTrue();

        authenticate("ROLE_ADMIN", "ROLE_SUPPORT");
        MockHttpServletRequest denied = new MockHttpServletRequest("GET", "/actuator/health");
        assertThat(interceptor.preHandle(denied, new MockHttpServletResponse(), new Object())).isFalse();
    }

    private static void authenticate(String... roles) {
        List<SimpleGrantedAuthority> authorities = List.of(roles).stream()
                .map(SimpleGrantedAuthority::new)
                .toList();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("1", null, authorities));
    }
}
