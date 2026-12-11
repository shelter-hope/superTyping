package com.typinggame.gateway.support.apikey;

import reactor.core.publisher.Mono;

/**
 * 开放读 API Key 校验端口：实现方负责调用 auth-svc 内部接口，失败以错误信号上抛，
 * 由 {@code OpenApiKeyFilter} 统一降级为 503。
 */
public interface ApiKeyValidator {

    Mono<ApiKeyValidation> validate(String plainKey);
}
