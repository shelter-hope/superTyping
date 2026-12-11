package com.typinggame.gateway.support.limit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 限流标识摘要：令牌/密钥只以 SHA-256 摘要进入内存桶或 Redis 键，避免明文凭证被留存。
 */
public final class KeyDigest {

    private KeyDigest() {
    }

    /** 返回十六进制 SHA-256；环境不支持时退化为固定标识（限流退化为全局桶，但不阻断请求）。 */
    public static String sha256Hex(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            return "sha256-unavailable";
        }
    }
}
