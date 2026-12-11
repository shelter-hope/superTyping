package com.typinggame.gateway;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.gateway.support.apikey.ApiKeyValidation;
import com.typinggame.gateway.support.apikey.ApiKeyValidator;
import com.typinggame.gateway.support.apikey.OpenApiScopes;
import com.typinggame.gateway.support.limit.KeyDigest;
import com.typinggame.gateway.support.limit.RateLimiter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

/**
 * 开放读 API（/api/v1/open/**）的密钥鉴权过滤器。
 *
 * <p>职责：要求请求头 {@code X-API-Key}，先按密钥摘要限流，再调用 auth-svc 校验并按路径校验 scope；
 * 通过后**删除明文密钥头**再转发下游，避免凭证进入服务日志。
 * 错误语义：缺/无效密钥 401，scope 不足 403，未登记的开放路径 404，auth-svc 不可用 503（fail-closed），
 * 单密钥频率超限或当日配额用尽 429（与凭证错误区分，便于第三方排障）。
 *
 * <p>限流在密钥校验之前执行：被限流的请求不会到达 auth-svc，因此不消耗每日配额。
 * 顺序在 {@link GatewayGuardFilter}（traceId/限流/内部路径拦截）之后，复用其生成的 traceId。
 */
@Component
public class OpenApiKeyFilter implements GlobalFilter, Ordered {

    static final String API_KEY_HEADER = "X-API-Key";
    private static final String OPEN_PREFIX = "/api/v1/open/";
    private static final Logger log = LoggerFactory.getLogger(OpenApiKeyFilter.class);

    private final ApiKeyValidator apiKeyValidator;
    private final RateLimiter openApiRateLimiter;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public OpenApiKeyFilter(ApiKeyValidator apiKeyValidator,
                            @Qualifier("openApiRateLimiter") RateLimiter openApiRateLimiter) {
        this.apiKeyValidator = apiKeyValidator;
        this.openApiRateLimiter = openApiRateLimiter;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (path == null || !path.startsWith(OPEN_PREFIX)) {
            return chain.filter(exchange);
        }
        String requiredScope = OpenApiScopes.requiredScope(path);
        if (requiredScope == null) {
            return writeError(exchange, HttpStatus.NOT_FOUND, "开放接口不存在");
        }
        String plainKey = exchange.getRequest().getHeaders().getFirst(API_KEY_HEADER);
        if (plainKey == null || plainKey.isBlank()) {
            return writeError(exchange, HttpStatus.UNAUTHORIZED, "缺少 API Key（请求头 X-API-Key）");
        }
        // 按密钥摘要先限流：命中上限的请求不再调用 auth-svc，避免消耗每日配额；
        // 限流实现故障时放行（fail-open），鉴权仍由后续校验兜底。
        return openApiRateLimiter.allow(KeyDigest.sha256Hex(plainKey), System.currentTimeMillis())
                .flatMap(rateAllowed -> Boolean.FALSE.equals(rateAllowed)
                        ? writeError(exchange, HttpStatus.TOO_MANY_REQUESTS, "API Key 调用频率超限，请稍后重试")
                        : validateAndForward(exchange, chain, path, plainKey, requiredScope));
    }

    private Mono<Void> validateAndForward(ServerWebExchange exchange,
                                          GatewayFilterChain chain,
                                          String path,
                                          String plainKey,
                                          String requiredScope) {
        return Mono.defer(() -> apiKeyValidator.validate(plainKey))
                .onErrorResume(error -> {
                    // 只包住校验调用：下游业务异常不能被误判成鉴权不可用
                    log.warn("开放接口密钥校验不可用: path={}, error={}", path, error.toString());
                    return Mono.just(ApiKeyValidation.unavailable());
                })
                .flatMap(validation -> {
                    if (!validation.available()) {
                        return writeError(exchange, HttpStatus.SERVICE_UNAVAILABLE, "开放接口鉴权暂不可用，请稍后重试");
                    }
                    if (!validation.valid()) {
                        return writeError(exchange, HttpStatus.UNAUTHORIZED, "API Key 无效或已失效");
                    }
                    if (!validation.scopes().contains(requiredScope)) {
                        return writeError(exchange, HttpStatus.FORBIDDEN, "API Key 缺少所需权限: " + requiredScope);
                    }
                    if (validation.quotaExceeded()) {
                        return writeError(exchange, HttpStatus.TOO_MANY_REQUESTS, "API Key 今日调用配额已用尽");
                    }
                    ServerHttpRequest request = exchange.getRequest().mutate()
                            .headers(headers -> headers.remove(API_KEY_HEADER))
                            .build();
                    return chain.filter(exchange.mutate().request(request).build());
                });
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }

    private Mono<Void> writeError(ServerWebExchange exchange, HttpStatus status, String message) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] body;
        try {
            body = objectMapper.writeValueAsBytes(new ApiError(status.value(), message, null));
        } catch (JsonProcessingException ex) {
            body = ("{\"code\":" + status.value() + ",\"msg\":\"开放接口鉴权失败\",\"data\":null}")
                    .getBytes(StandardCharsets.UTF_8);
        }
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }

    /** 与 ResultMessage 同构的错误体，保持前端/第三方解析一致。 */
    public record ApiError(Integer code, String msg, Object data) {
    }
}
