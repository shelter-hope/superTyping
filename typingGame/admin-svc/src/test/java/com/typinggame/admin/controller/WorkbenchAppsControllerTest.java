package com.typinggame.admin.controller;

import com.typinggame.admin.dto.RemoteAppDTO;
import com.typinggame.admin.service.RemoteAppCatalogService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 工作台应用目录：普通登录用户即可访问，可见性完全由条目 requiredRoles 与当前 authorities 决定。
 */
class WorkbenchAppsControllerTest {

    private final RemoteAppCatalogService catalog = mock(RemoteAppCatalogService.class);
    private final WorkbenchAppsController controller = new WorkbenchAppsController(catalog);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listAppsUsesCurrentAuthorities() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "7", null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        when(catalog.listVisibleApps(any())).thenReturn(List.of());

        assertTrue(controller.listApps().getBody().getData().isEmpty());

        ArgumentCaptor<Collection<GrantedAuthority>> authorities = ArgumentCaptor.forClass(Collection.class);
        verify(catalog).listVisibleApps(authorities.capture());
        assertEquals("ROLE_USER", authorities.getValue().iterator().next().getAuthority());
    }

    @Test
    void returnsVisibleAppsAsIs() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "7", null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        when(catalog.listVisibleApps(any())).thenReturn(List.of(new RemoteAppDTO()));

        assertEquals(1, controller.listApps().getBody().getData().size());
    }
}
