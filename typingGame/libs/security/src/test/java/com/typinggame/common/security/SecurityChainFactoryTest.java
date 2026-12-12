package com.typinggame.common.security;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.security.web.DefaultSecurityFilterChain;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 安全链构建器：声明顺序即优先级；build 固定装配 STATELESS、JWT 过滤器、OPTIONS 放行与 authenticated 兜底。
 */
class SecurityChainFactoryTest {

    private final JwtAuthenticationFilter jwtFilter = mock(JwtAuthenticationFilter.class);

    @Test
    void builderCollectsRulesAndReturnsSelf() {
        SecurityChainFactory factory = SecurityChainFactory.chain(jwtFilter);

        assertThat(factory.disableCors()).isSameAs(factory);
        assertThat(factory.disableAnonymous()).isSameAs(factory);
        assertThat(factory.permit("/public/**")).isSameAs(factory);
        assertThat(factory.permit(HttpMethod.GET, "/open/**", "/docs/**")).isSameAs(factory);
        assertThat(factory.requireRole("/api/v1/admin/**", "admin")).isSameAs(factory);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void buildAppliesSkeletonRulesAndFilter() throws Exception {
        HttpSecurity http = mock(HttpSecurity.class);
        when(http.csrf(any())).thenAnswer(invocation -> http);
        when(http.sessionManagement(any())).thenAnswer(invocation -> http);
        when(http.cors(any())).thenAnswer(invocation -> http);
        when(http.anonymous(any())).thenAnswer(invocation -> http);
        when(http.addFilterBefore(any(), any())).thenAnswer(invocation -> http);
        AuthorizeHttpRequestsConfigurer.AuthorizationManagerRequestMatcherRegistry registry =
                mock(AuthorizeHttpRequestsConfigurer.AuthorizationManagerRequestMatcherRegistry.class, RETURNS_DEEP_STUBS);
        when(http.authorizeHttpRequests(any())).thenAnswer(invocation -> {
            Customizer<AuthorizeHttpRequestsConfigurer.AuthorizationManagerRequestMatcherRegistry> customizer =
                    invocation.getArgument(0);
            customizer.customize(registry);
            return http;
        });
        DefaultSecurityFilterChain chain = mock(DefaultSecurityFilterChain.class);
        when(http.build()).thenReturn(chain);

        SecurityFilterChain result = SecurityChainFactory.chain(jwtFilter)
                .disableCors()
                .disableAnonymous()
                .permit("/public/**")
                .permit(HttpMethod.GET, "/open/**")
                .requireRole("/api/v1/admin/**", "admin")
                .build(http);

        assertThat(result).isSameAs(chain);
        verify(http).sessionManagement(any());
        verify(http).cors(any());
        verify(http).anonymous(any());
        verify(http).addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        verify(registry).requestMatchers(HttpMethod.OPTIONS, "/**");
        verify(registry).requestMatchers("/public/**");
        verify(registry).requestMatchers(HttpMethod.GET, "/open/**");
        verify(registry).requestMatchers("/api/v1/admin/**");
        verify(registry).anyRequest();
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void buildSkipsCorsAndAnonymousWhenNotDisabled() throws Exception {
        HttpSecurity http = mock(HttpSecurity.class);
        when(http.csrf(any())).thenAnswer(invocation -> http);
        when(http.sessionManagement(any())).thenAnswer(invocation -> http);
        when(http.addFilterBefore(any(), any())).thenAnswer(invocation -> http);
        AuthorizeHttpRequestsConfigurer.AuthorizationManagerRequestMatcherRegistry registry =
                mock(AuthorizeHttpRequestsConfigurer.AuthorizationManagerRequestMatcherRegistry.class, RETURNS_DEEP_STUBS);
        when(http.authorizeHttpRequests(any())).thenAnswer(invocation -> {
            Customizer<AuthorizeHttpRequestsConfigurer.AuthorizationManagerRequestMatcherRegistry> customizer =
                    invocation.getArgument(0);
            customizer.customize(registry);
            return http;
        });
        when(http.build()).thenReturn(mock(DefaultSecurityFilterChain.class));

        SecurityChainFactory.chain(jwtFilter).build(http);

        verify(http, never()).cors(any());
        verify(http, never()).anonymous(any());
    }
}
