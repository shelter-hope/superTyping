package com.typinggame.auth.support.mfa;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * MFA 密钥静态加密：AES-GCM 往返、密钥派生回退、损坏/异钥密文降级为 null、非法配置立即失败。
 */
class MfaSecretCipherTest {

    private static final String KEY_32 = Base64.getEncoder().encodeToString(new byte[32]);

    @Test
    void roundTripsWithConfiguredKey() {
        MfaSecretCipher cipher = new MfaSecretCipher(KEY_32, "jwt-secret");

        String encrypted = cipher.encrypt("JBSWY3DPEHPK3PXP");

        assertNotEquals("JBSWY3DPEHPK3PXP", encrypted);
        assertEquals("JBSWY3DPEHPK3PXP", cipher.decrypt(encrypted));
    }

    @Test
    void derivesKeyFromJwtSecretWhenNotConfigured() {
        MfaSecretCipher cipher = new MfaSecretCipher(" ", "jwt-secret");
        assertEquals("secret", cipher.decrypt(cipher.encrypt("secret")));
    }

    @Test
    void encryptNullReturnsNull() {
        MfaSecretCipher cipher = new MfaSecretCipher(KEY_32, "jwt-secret");
        assertNull(cipher.encrypt(null));
    }

    @Test
    void decryptRejectsBlankTruncatedOrMalformedPayload() {
        MfaSecretCipher cipher = new MfaSecretCipher(KEY_32, "jwt-secret");
        assertNull(cipher.decrypt(null));
        assertNull(cipher.decrypt("  "));
        assertNull(cipher.decrypt(Base64.getEncoder().encodeToString(new byte[12])));
        assertNull(cipher.decrypt("not-base64!!"));
    }

    @Test
    void decryptReturnsNullWhenKeyChanged() {
        MfaSecretCipher source = new MfaSecretCipher(KEY_32, "jwt-secret");
        MfaSecretCipher other = new MfaSecretCipher(
                Base64.getEncoder().encodeToString(new byte[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16}),
                "jwt-secret");

        assertNull(other.decrypt(source.encrypt("secret")));
    }

    @Test
    void rejectsInvalidConfiguredKey() {
        assertThrows(IllegalArgumentException.class,
                () -> new MfaSecretCipher(Base64.getEncoder().encodeToString(new byte[8]), "jwt-secret"));
        assertThrows(IllegalArgumentException.class,
                () -> new MfaSecretCipher("###", "jwt-secret"));
        assertTrue(KEY_32.length() > 0);
    }
}
