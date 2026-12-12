package com.typinggame.auth.support.mfa;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * TOTP 密钥静态加密：AES-256-GCM，输出 Base64(iv + 密文 + tag)。
 *
 * <p>密钥来源优先取 {@code auth.mfa.encryption-key}（Base64 的 16/24/32 字节）；
 * 未配置时用 jwt.secret 的 SHA-256 派生，保证本地开发无需新增配置。
 * 生产必须显式配置：更换该密钥会导致历史 MFA 密钥不可解密，用户需用恢复码停用后重新绑定。
 * 解密失败只记告警并返回 null，避免把密文异常升级成登录 500。
 */
@Component
public class MfaSecretCipher {

    private static final Logger log = LoggerFactory.getLogger(MfaSecretCipher.class);

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String DERIVE_CONTEXT = "typinggame:mfa:secret:v1";

    private final SecretKeySpec key;

    public MfaSecretCipher(@Value("${auth.mfa.encryption-key:}") String configuredKey,
                           @Value("${jwt.secret}") String jwtSecret) {
        this.key = new SecretKeySpec(resolveKey(configuredKey, jwtSecret), "AES");
        if (configuredKey == null || configuredKey.isBlank()) {
            log.warn("未配置 AUTH_MFA_ENCRYPTION_KEY，MFA 密钥使用 JWT 密钥派生加密；生产环境必须显式配置");
        }
    }

    /** 加密明文密钥；空输入返回 null，由调用方保证只在已生成密钥时调用。 */
    public String encrypt(String plaintext) {
        if (plaintext == null) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] cipherText = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] payload = ByteBuffer.allocate(iv.length + cipherText.length)
                    .put(iv)
                    .put(cipherText)
                    .array();
            return Base64.getEncoder().encodeToString(payload);
        } catch (Exception exception) {
            // 加密失败属于服务端配置/环境问题，直接失败比静默存明文安全
            throw new IllegalStateException("MFA 密钥加密失败", exception);
        }
    }

    /** 解密；密文损坏或密钥已更换时返回 null，不抛出到业务层。 */
    public String decrypt(String payload) {
        if (payload == null || payload.isBlank()) {
            return null;
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(payload);
            if (bytes.length <= IV_BYTES) {
                return null;
            }
            byte[] iv = new byte[IV_BYTES];
            System.arraycopy(bytes, 0, iv, 0, IV_BYTES);
            byte[] cipherText = new byte[bytes.length - IV_BYTES];
            System.arraycopy(bytes, IV_BYTES, cipherText, 0, cipherText.length);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            return new String(cipher.doFinal(cipherText), StandardCharsets.UTF_8);
        } catch (Exception exception) {
            log.warn("MFA 密钥解密失败，按未绑定处理：{}", exception.getMessage());
            return null;
        }
    }

    private byte[] resolveKey(String configuredKey, String jwtSecret) {
        if (configuredKey != null && !configuredKey.isBlank()) {
            byte[] decoded = Base64.getDecoder().decode(configuredKey.trim());
            if (decoded.length != 16 && decoded.length != 24 && decoded.length != 32) {
                throw new IllegalArgumentException("AUTH_MFA_ENCRYPTION_KEY 必须是 Base64 的 16/24/32 字节");
            }
            return decoded;
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return digest.digest((DERIVE_CONTEXT + ":" + jwtSecret).getBytes(StandardCharsets.UTF_8));
        } catch (Exception exception) {
            throw new IllegalStateException("无法初始化 MFA 密钥", exception);
        }
    }
}
