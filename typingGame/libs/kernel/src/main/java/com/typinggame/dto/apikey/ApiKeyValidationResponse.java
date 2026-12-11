package com.typinggame.dto.apikey;

import java.util.List;

/**
 * 开放读 API 密钥校验结果（auth-svc → 网关）。
 * valid=false 表示密钥不存在、已吊销或已过期；网关据此统一返回 401，不区分原因以免探测。
 * quotaExceeded=true 表示密钥有效但当日配额已用尽，网关返回 429，与凭证错误区分。
 * 网关侧有同名 JSON 契约镜像（WebFlux 模块不能依赖 kernel，避免引入 Spring MVC/Web 栈）。
 */
public record ApiKeyValidationResponse(boolean valid, Long keyId, Integer userId, List<String> scopes,
                                       boolean quotaExceeded) {

    public static ApiKeyValidationResponse invalid() {
        return new ApiKeyValidationResponse(false, null, null, List.of(), false);
    }
}
