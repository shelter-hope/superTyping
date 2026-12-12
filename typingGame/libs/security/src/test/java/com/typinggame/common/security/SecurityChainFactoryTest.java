package com.typinggame.common.security;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * 安全链构建器：所有声明方法必须可链式组合并保持顺序即优先级；build 依赖真实 HttpSecurity，交由各服务集成测试守护。
 */
class SecurityChainFactoryTest {

    @Test
    void builderCollectsRulesAndReturnsSelf() {
        SecurityChainFactory factory = SecurityChainFactory.chain(mock(JwtAuthenticationFilter.class));

        assertThat(factory.disableCors()).isSameAs(factory);
        assertThat(factory.disableAnonymous()).isSameAs(factory);
        assertThat(factory.permit("/public/**")).isSameAs(factory);
        assertThat(factory.permit(HttpMethod.GET, "/open/**", "/docs/**")).isSameAs(factory);
        assertThat(factory.requireRole("/api/v1/admin/**", "admin")).isSameAs(factory);
    }
}
