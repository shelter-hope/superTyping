package com.typinggame.admin.service;

import com.typinggame.admin.config.RemoteAppProperties;
import com.typinggame.admin.dto.RemoteAppDTO;
import com.typinggame.admin.service.impl.RemoteAppCatalogServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 远程应用目录纯单测（不起 Spring 容器）：角色门禁、非法条目跳过、排序稳定性与 DTO 形状。
 * 「读失败降级」语义对应 brokenEntry 用例：单条配置缺失不中断清单。
 */
class RemoteAppCatalogServiceTest {

    private RemoteAppCatalogService service;
    private RemoteAppProperties properties;

    @BeforeEach
    void setUp() {
        properties = new RemoteAppProperties();
        service = new RemoteAppCatalogServiceImpl(properties);
    }

    private static RemoteAppProperties.AppSpec spec(String entryUrl, List<String> allowedOrigins,
                                                    Integer order, List<String> requiredRoles) {
        RemoteAppProperties.AppSpec spec = new RemoteAppProperties.AppSpec();
        spec.setTitle("标题");
        spec.setBlurb("简介");
        spec.setIcon("chart");
        spec.setOrder(order);
        spec.setCategory("biz");
        spec.setPermissions(List.of("finance"));
        spec.setBasePath("/finance");
        spec.setHomePath("/finance");
        spec.setEntryUrl(entryUrl);
        spec.setAllowedOrigins(allowedOrigins);
        spec.setRequiredRoles(requiredRoles);
        return spec;
    }

    private void putApp(String appId, RemoteAppProperties.AppSpec appSpec) {
        properties.getRemoteApps().put(appId, appSpec);
    }

    @Test
    void emptyConfigReturnsEmptyList() {
        assertThat(service.listVisibleApps(List.of(new SimpleGrantedAuthority("ROLE_USER")))).isEmpty();
    }

    @Test
    void loggedInUserSeesOnlyEntriesWithoutRoleRequirement() {
        putApp("finance-demo", spec("http://localhost:3100", List.of("http://localhost:3100"), 70, List.of()));
        putApp("secret-app", spec("https://secret.example.com", List.of("https://secret.example.com"), 80, List.of("ADMIN")));

        List<RemoteAppDTO> apps = service.listVisibleApps(List.of(new SimpleGrantedAuthority("ROLE_USER")));

        assertThat(apps).extracting(RemoteAppDTO::getId).containsExactly("finance-demo");
    }

    @Test
    void adminSeesAllEntries() {
        putApp("finance-demo", spec("http://localhost:3100", List.of("http://localhost:3100"), 70, List.of()));
        putApp("secret-app", spec("https://secret.example.com", List.of("https://secret.example.com"), 80, List.of("ADMIN")));

        List<RemoteAppDTO> apps = service.listVisibleApps(
                List.of(new SimpleGrantedAuthority("ROLE_USER"), new SimpleGrantedAuthority("ROLE_ADMIN")));

        assertThat(apps).extracting(RemoteAppDTO::getId).containsExactly("finance-demo", "secret-app");
    }

    @Test
    void entryWithoutRequiredRoleIsHiddenEvenWhenOtherRoleHeld() {
        // requiredRoles 非空即整条目门禁：持有 USER 不足以看到要求 MANAGER 的条目
        putApp("manager-app", spec("https://m.example.com", List.of("https://m.example.com"), 10, List.of("MANAGER")));

        List<RemoteAppDTO> apps = service.listVisibleApps(
                List.of(new SimpleGrantedAuthority("ROLE_USER"), new SimpleGrantedAuthority("ROLE_ADMIN")));

        assertThat(apps).isEmpty();
    }

    @Test
    void brokenEntryIsSkippedWithoutAffectingOthers() {
        // 缺 entryUrl 的条目跳过（降级不中断清单），缺 allowedOrigins 的条目同理
        putApp("broken-entry", spec("", List.of("http://localhost:3100"), 10, List.of()));
        putApp("broken-origins", spec("http://localhost:3100", List.of(), 20, List.of()));
        putApp("finance-demo", spec("http://localhost:3100", List.of("http://localhost:3100"), 30, List.of()));

        List<RemoteAppDTO> apps = service.listVisibleApps(List.of(new SimpleGrantedAuthority("ROLE_USER")));

        assertThat(apps).extracting(RemoteAppDTO::getId).containsExactly("finance-demo");
    }

    @Test
    void entriesSortedByOrderThenIdStable() {
        putApp("beta", spec("https://b.example.com", List.of("https://b.example.com"), 70, List.of()));
        putApp("alpha", spec("https://a.example.com", List.of("https://a.example.com"), 70, List.of()));
        putApp("first", spec("https://f.example.com", List.of("https://f.example.com"), 10, List.of()));

        List<RemoteAppDTO> apps = service.listVisibleApps(List.of(new SimpleGrantedAuthority("ROLE_USER")));

        assertThat(apps).extracting(RemoteAppDTO::getId).containsExactly("first", "alpha", "beta");
    }

    @Test
    void dtoShapeCarriesRemoteEntryAndPassthroughFields() {
        RemoteAppProperties.AppSpec appSpec =
                spec("http://localhost:3100", List.of("http://localhost:3100", "https://finance.example.com"), 70, List.of());
        putApp("finance-demo", appSpec);

        RemoteAppDTO app = service.listVisibleApps(List.of(new SimpleGrantedAuthority("ROLE_USER"))).get(0);

        assertThat(app.getId()).isEqualTo("finance-demo");
        assertThat(app.getOrder()).isEqualTo(70);
        assertThat(app.getCategory()).isEqualTo("biz");
        assertThat(app.getPermissions()).containsExactly("finance");
        assertThat(app.getBasePath()).isEqualTo("/finance");
        assertThat(app.getRemote().getEntryUrl()).isEqualTo("http://localhost:3100");
        assertThat(app.getRemote().getAllowedOrigins())
                .containsExactly("http://localhost:3100", "https://finance.example.com");
        assertThat(app.getRemote().getSandbox()).isEqualTo("iframe");
    }
}
