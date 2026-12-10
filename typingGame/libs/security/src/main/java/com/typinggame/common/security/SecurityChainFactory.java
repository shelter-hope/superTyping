package com.typinggame.common.security;

import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.util.ArrayList;
import java.util.List;

/**
 * 微服务安全链的唯一装配入口：固定 STATELESS + JWT 过滤器 + OPTIONS 放行 + 末尾 authenticated 的骨架，
 * 各服务只声明自己的放行清单（按声明顺序生效，先匹配先生效，顺序即优先级）。
 *
 * <p>设计意图：security 策略属于基础设施，不应在每个服务复制 50 行；同时白名单顺序敏感，
 * 因此提供显式 builder 而不是约定式配置，避免隐式合并改变匹配结果。
 *
 * <p>线程安全：builder 非线程安全（仅在 @Bean 方法内单次构建）；产出的 SecurityFilterChain 由 Spring 管理。
 */
public final class SecurityChainFactory {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final List<Rule> rules = new ArrayList<>();
    private boolean corsDisabled;
    private boolean anonymousDisabled;

    private SecurityChainFactory(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    /** 创建一个安全链构建器；过滤器由各服务从容器注入。 */
    public static SecurityChainFactory chain(JwtAuthenticationFilter jwtAuthenticationFilter) {
        return new SecurityChainFactory(jwtAuthenticationFilter);
    }

    /** CORS 统一由 api-gateway 处理；微服务重复配置会产生冲突的 ACAO 头（表现为浏览器网络失败）。 */
    public SecurityChainFactory disableCors() {
        this.corsDisabled = true;
        return this;
    }

    /** 关闭匿名身份；未认证请求将直接 401 而不是以 anonymous 身份进入业务。 */
    public SecurityChainFactory disableAnonymous() {
        this.anonymousDisabled = true;
        return this;
    }

    /** 按路径放行（不限方法）。 */
    public SecurityChainFactory permit(String... patterns) {
        rules.add(new Rule(null, patterns, null));
        return this;
    }

    /** 按「方法 + 路径」放行，例如公开只读接口。 */
    public SecurityChainFactory permit(HttpMethod method, String... patterns) {
        rules.add(new Rule(method, patterns, null));
        return this;
    }

    /** 要求指定角色（Spring 会自动补 ROLE_ 前缀）。 */
    public SecurityChainFactory requireRole(String pattern, String role) {
        rules.add(new Rule(null, new String[]{pattern}, role));
        return this;
    }

    /** 构建 SecurityFilterChain；调用方仍需在配置类上使用 @EnableWebSecurity。 */
    public SecurityFilterChain build(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        if (corsDisabled) {
            http.cors(cors -> cors.disable());
        }
        if (anonymousDisabled) {
            http.anonymous(anonymous -> anonymous.disable());
        }
        http.authorizeHttpRequests(auth -> {
            auth.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll();
            for (Rule rule : rules) {
                var matcher = rule.method() == null
                        ? auth.requestMatchers(rule.patterns())
                        : auth.requestMatchers(rule.method(), rule.patterns());
                if (rule.role() == null) {
                    matcher.permitAll();
                } else {
                    matcher.hasRole(rule.role());
                }
            }
            auth.anyRequest().authenticated();
        });
        http.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /** 单条匹配规则；method 为 null 表示不限方法，role 为 null 表示 permitAll。 */
    private record Rule(HttpMethod method, String[] patterns, String role) {
    }
}
