package com.typinggame.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * 全服务 traceId 入口：读取网关透传的 X-Trace-Id，写入 MDC 与响应头，并在请求结束后清理。
 *
 * <p>为什么放在 kernel 的 com.typinggame.common.web：各服务都以
 * {@code scanBasePackages = "com.typinggame.common"} 启动，放在这里即可统一生效，
 * 避免每个服务复制一份过滤器。网关是 WebFlux，不扫描 common，由它自行生成并透传请求头。
 *
 * <p>线程安全：MDC 为线程绑定，Finally 中 remove，避免线程池复用导致串号。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    public static final String TRACE_HEADER = "X-Trace-Id";
    public static final String MDC_KEY = "traceId";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String traceId = normalize(request.getHeader(TRACE_HEADER));
        MDC.put(MDC_KEY, traceId);
        response.setHeader(TRACE_HEADER, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }

    /** 只接受长度 8–64 的十六进制/连字符，防止把任意内容写进日志与响应头。 */
    private String normalize(String candidate) {
        if (candidate == null) {
            return newTraceId();
        }
        String trimmed = candidate.trim();
        if (trimmed.length() < 8 || trimmed.length() > 64 || !trimmed.matches("[A-Za-z0-9-]+")) {
            return newTraceId();
        }
        return trimmed;
    }

    private String newTraceId() {
        return UUID.randomUUID().toString();
    }
}
