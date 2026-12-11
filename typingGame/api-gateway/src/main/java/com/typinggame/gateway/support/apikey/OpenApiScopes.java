package com.typinggame.gateway.support.apikey;

/**
 * 开放读路径 → 所需 scope 映射（网关侧唯一注册点）。
 *
 * <p>新增开放能力时同步修改三处：本映射、auth-svc {@code ApiKeySecrets.ALLOWED_SCOPES}、
 * 网关路由表与文档；scope 字符串是跨服务契约，必须逐字一致。
 *
 * <p>纯函数无状态，可并发调用。
 */
public final class OpenApiScopes {

    public static final String SCOPE_LEADERBOARD_READ = "leaderboard:read";
    public static final String SCOPE_DICTIONARY_READ = "dictionary:read";

    private static final String LEADERBOARD_PREFIX = "/api/v1/open/leaderboard";
    private static final String DICTIONARY_PREFIX = "/api/v1/open/dictionaries";

    private OpenApiScopes() {
    }

    /** 返回该开放路径所需 scope；未登记的开放路径返回 null（网关按 404 处理）。 */
    public static String requiredScope(String path) {
        if (path == null) {
            return null;
        }
        if (matches(path, LEADERBOARD_PREFIX)) {
            return SCOPE_LEADERBOARD_READ;
        }
        if (matches(path, DICTIONARY_PREFIX)) {
            return SCOPE_DICTIONARY_READ;
        }
        return null;
    }

    private static boolean matches(String path, String prefix) {
        return path.equals(prefix) || path.startsWith(prefix + "/");
    }
}
