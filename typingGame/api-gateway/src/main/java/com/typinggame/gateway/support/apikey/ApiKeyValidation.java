package com.typinggame.gateway.support.apikey;

import java.util.Set;

/**
 * 网关侧的密钥校验结果。
 *
 * <p>{@code available=false} 表示 auth-svc 不可达/超时：与「密钥无效」区分开，
 * 前者返回 503（鉴权不可用），后者返回 401，避免把基础设施故障伪装成用户凭证错误。
 * {@code quotaExceeded=true} 表示密钥有效但当日配额用尽，网关返回 429 而不是 401/403。
 */
public record ApiKeyValidation(boolean available, boolean valid, Set<String> scopes, boolean quotaExceeded) {

    public static ApiKeyValidation unavailable() {
        return new ApiKeyValidation(false, false, Set.of(), false);
    }
}
