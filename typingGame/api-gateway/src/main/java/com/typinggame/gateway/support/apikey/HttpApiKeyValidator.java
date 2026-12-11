package com.typinggame.gateway.support.apikey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 通过 auth-svc 内部接口校验开放读 API Key（POST /api/v1/internal/api-keys/validate）。
 *
 * <p>失败策略：网络错误/超时/5xx 直接以错误信号上抛，由过滤器转 503（fail-closed），
 * 绝不在鉴权服务不可用时放行；超时可配置，避免 auth-svc 抖动拖住开放调用。
 *
 * <p>响应契约与 kernel {@code ApiKeyValidationResponse} 保持同构（网关是 WebFlux 模块，
 * 不能引入 kernel 的 Spring MVC/Web 依赖，因此本地镜像 JSON 结构）。
 */
@Component
public class HttpApiKeyValidator implements ApiKeyValidator {

    private final WebClient webClient;
    private final String validatePath;
    private final Duration timeout;

    public HttpApiKeyValidator(WebClient.Builder openApiWebClientBuilder,
                               @Value("${typing.gateway.open-api.auth-service-url:lb://auth-svc}") String authServiceUrl,
                               @Value("${typing.gateway.open-api.validate-path:/auth-svc/api/v1/internal/api-keys/validate}")
                               String validatePath,
                               @Value("${typing.gateway.open-api.timeout-ms:800}") long timeoutMs) {
        this.webClient = openApiWebClientBuilder.baseUrl(authServiceUrl).build();
        this.validatePath = validatePath;
        this.timeout = Duration.ofMillis(timeoutMs);
    }

    @Override
    public Mono<ApiKeyValidation> validate(String plainKey) {
        return webClient.post()
                .uri(validatePath)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("key", plainKey))
                .retrieve()
                .bodyToMono(ValidationEnvelope.class)
                .timeout(timeout)
                .map(envelope -> {
                    ValidationData data = envelope == null ? null : envelope.data();
                    if (data == null || !Boolean.TRUE.equals(data.valid())) {
                        return new ApiKeyValidation(true, false, Set.of(), false);
                    }
                    Set<String> scopes = data.scopes() == null ? Set.of() : Set.copyOf(data.scopes());
                    return new ApiKeyValidation(true, true, scopes, Boolean.TRUE.equals(data.quotaExceeded()));
                });
    }

    /** 与 ResultMessage 同构的信封；data 为空按无效密钥处理。 */
    public record ValidationEnvelope(Integer code, String msg, ValidationData data) {
    }

    public record ValidationData(Boolean valid, Long keyId, Integer userId, List<String> scopes,
                                 Boolean quotaExceeded) {
    }
}
