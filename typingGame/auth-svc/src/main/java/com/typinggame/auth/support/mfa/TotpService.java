package com.typinggame.auth.support.mfa;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.OptionalLong;

/**
 * TOTP（RFC 6238）实现：30 秒步长、SHA-1、6 位验证码，验证窗口为当前步进前后各 1 步。
 *
 * <p>不引入第三方 OTP 依赖：算法固定且标准明确，JDK 的 HMAC-SHA1 足以实现；
 * 密钥用 20 字节随机数并按 Base32（无填充）编码，认证器 App 可直接识别。
 * 本类无共享可变状态，线程安全。
 */
@Component
public class TotpService {

    public static final int CODE_DIGITS = 6;
    public static final long STEP_SECONDS = 30;

    private static final int SECRET_BYTES = 20;
    private static final char[] BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String HMAC_ALGORITHM = "HmacSHA1";

    /** 生成新的 Base32 TOTP 密钥（160 位随机数）。 */
    public String generateSecret() {
        byte[] bytes = new byte[SECRET_BYTES];
        RANDOM.nextBytes(bytes);
        return base32Encode(bytes);
    }

    /**
     * 校验验证码并返回命中的时间步进。
     * 允许前后各 1 步容差以抵消客户端与服务端时钟漂移；返回步进供调用方做重放保护。
     */
    public OptionalLong matchingStep(String secret, String code, long epochSeconds) {
        if (secret == null || secret.isBlank() || code == null) {
            return OptionalLong.empty();
        }
        String normalized = code.replaceAll("\\s", "");
        if (!normalized.matches("\\d{" + CODE_DIGITS + "}")) {
            return OptionalLong.empty();
        }
        byte[] key;
        try {
            key = base32Decode(secret);
        } catch (IllegalArgumentException exception) {
            return OptionalLong.empty();
        }
        long counter = Math.floorDiv(epochSeconds, STEP_SECONDS);
        for (long step = counter - 1; step <= counter + 1; step++) {
            if (step < 0) {
                continue;
            }
            if (normalized.equals(hotp(key, step))) {
                return OptionalLong.of(step);
            }
        }
        return OptionalLong.empty();
    }

    /** 生成 otpauth:// 绑定链接，认证器 App 扫码或手动输入均可识别。 */
    public String otpauthUri(String issuer, String account, String secret) {
        String safeIssuer = issuer == null || issuer.isBlank() ? "KeyDom" : issuer.trim();
        String safeAccount = account == null || account.isBlank() ? "user" : account.trim();
        String label = urlEncode(safeIssuer + ":" + safeAccount);
        return "otpauth://totp/" + label
                + "?secret=" + secret
                + "&issuer=" + urlEncode(safeIssuer)
                + "&algorithm=SHA1&digits=" + CODE_DIGITS + "&period=" + STEP_SECONDS;
    }

    private String hotp(byte[] key, long counter) {
        try {
            byte[] counterBytes = new byte[8];
            for (int index = 7; index >= 0; index--) {
                counterBytes[index] = (byte) (counter & 0xFF);
                counter >>>= 8;
            }
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(key, HMAC_ALGORITHM));
            byte[] hash = mac.doFinal(counterBytes);
            int offset = hash[hash.length - 1] & 0x0F;
            int binary = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);
            int otp = binary % 1_000_000;
            return String.format(Locale.ROOT, "%06d", otp);
        } catch (Exception exception) {
            // 密钥非法或算法不可用时不应放行，统一按校验失败处理
            return "";
        }
    }

    private static String base32Encode(byte[] data) {
        StringBuilder builder = new StringBuilder((data.length * 8 + 4) / 5);
        int buffer = 0;
        int bitsLeft = 0;
        for (byte value : data) {
            buffer = (buffer << 8) | (value & 0xFF);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                builder.append(BASE32_ALPHABET[(buffer >> (bitsLeft - 5)) & 0x1F]);
                bitsLeft -= 5;
            }
        }
        if (bitsLeft > 0) {
            builder.append(BASE32_ALPHABET[(buffer << (5 - bitsLeft)) & 0x1F]);
        }
        return builder.toString();
    }

    private static byte[] base32Decode(String encoded) {
        String normalized = encoded.replace("=", "").replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        int buffer = 0;
        int bitsLeft = 0;
        byte[] output = new byte[normalized.length() * 5 / 8];
        int index = 0;
        for (char character : normalized.toCharArray()) {
            int value = base32Value(character);
            if (value < 0) {
                throw new IllegalArgumentException("非法 Base32 字符");
            }
            buffer = (buffer << 5) | value;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                output[index++] = (byte) ((buffer >> (bitsLeft - 8)) & 0xFF);
                bitsLeft -= 8;
            }
        }
        if (index == output.length) {
            return output;
        }
        byte[] trimmed = new byte[index];
        System.arraycopy(output, 0, trimmed, 0, index);
        return trimmed;
    }

    private static int base32Value(char character) {
        if (character >= 'A' && character <= 'Z') {
            return character - 'A';
        }
        if (character >= '2' && character <= '7') {
            return character - '2' + 26;
        }
        return -1;
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
