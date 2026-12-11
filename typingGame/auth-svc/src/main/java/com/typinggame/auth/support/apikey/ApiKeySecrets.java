package com.typinggame.auth.support.apikey;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 开放读 API 密钥的生成、哈希与 scope 约定（auth-svc 与网关共享的字符串契约）。
 *
 * <p>密钥格式：{@code kd_} + 32 字节安全随机数的 base64url（无填充），共 46 字符。
 * 库中只存 SHA-256 十六进制哈希与前 10 字符前缀；scope 取值固定为下方常量，
 * 新增开放能力时同时扩展 {@link #ALLOWED_SCOPES} 与网关的路径映射。
 *
 * <p>线程安全：仅使用不可变常量与线程安全的 {@link SecureRandom}，可并发调用。
 */
public final class ApiKeySecrets {

    public static final String PREFIX = "kd_";
    public static final String SCOPE_LEADERBOARD_READ = "leaderboard:read";
    public static final String SCOPE_DICTIONARY_READ = "dictionary:read";
    public static final Set<String> ALLOWED_SCOPES = Set.of(SCOPE_LEADERBOARD_READ, SCOPE_DICTIONARY_READ);
    public static final int MAX_KEY_LENGTH = 128;
    private static final int PREFIX_LENGTH = 10;
    private static final int SECRET_BYTES = 32;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private ApiKeySecrets() {
    }

    /** 生成明文密钥（仅返回一次给创建方）。 */
    public static String generate() {
        byte[] bytes = new byte[SECRET_BYTES];
        RANDOM.nextBytes(bytes);
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** SHA-256 十六进制哈希；非法输入返回空串由调用方判定无效。 */
    public static String hash(String plainKey) {
        if (plainKey == null) {
            return "";
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(plainKey.getBytes(StandardCharsets.UTF_8));
            char[] out = new char[digest.length * 2];
            for (int i = 0; i < digest.length; i++) {
                int value = digest[i] & 0xFF;
                out[i * 2] = HEX[value >>> 4];
                out[i * 2 + 1] = HEX[value & 0x0F];
            }
            return new String(out);
        } catch (NoSuchAlgorithmException ex) {
            // JDK 必带 SHA-256；走到这里说明运行环境被裁剪，按摘要失败处理而不是放行
            throw new IllegalStateException("当前运行环境不支持 SHA-256", ex);
        }
    }

    /** 展示用前缀（不含完整密钥）。 */
    public static String displayPrefix(String plainKey) {
        return plainKey.length() <= PREFIX_LENGTH ? plainKey : plainKey.substring(0, PREFIX_LENGTH);
    }

    /** 过滤未知 scope 并去重；空输入表示授予全部可用 scope。 */
    public static List<String> normalizeScopes(List<String> scopes) {
        if (scopes == null || scopes.isEmpty()) {
            // 固定顺序，保证库内 scopes 字符串稳定可比较、便于审计
            return List.of(SCOPE_LEADERBOARD_READ, SCOPE_DICTIONARY_READ);
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String scope : scopes) {
            String value = scope == null ? "" : scope.trim();
            if (!ALLOWED_SCOPES.contains(value)) {
                throw new IllegalArgumentException("不支持的 scope: " + value);
            }
            normalized.add(value);
        }
        return List.copyOf(normalized);
    }
}
