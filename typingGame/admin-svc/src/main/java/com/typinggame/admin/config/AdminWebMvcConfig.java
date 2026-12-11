package com.typinggame.admin.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * admin-svc Web 层装配：把后台三分域准入拦截器挂到 /api/v1/admin/** 上。
 * 不在此处做安全链配置（见 SecurityConfig），避免鉴权与授权两套规则交叉。
 */
@Configuration
public class AdminWebMvcConfig implements WebMvcConfigurer {

    private final AdminDomainInterceptor adminDomainInterceptor;

    public AdminWebMvcConfig(AdminDomainInterceptor adminDomainInterceptor) {
        this.adminDomainInterceptor = adminDomainInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(adminDomainInterceptor).addPathPatterns("/api/v1/admin/**");
    }
}
