package com.typinggame.auth.support.mfa;

import org.junit.jupiter.api.Test;

import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TOTP 算法契约：用 RFC 6238 附录 B 的 SHA-1 向量守护 6 位截断与时间步进，
 * 避免手写 HMAC 动态截断在重构后静默偏位。
 */
class TotpServiceTest {

    /** RFC 6238 测试密钥（ASCII "12345678901234567890"）的 Base32 形式。 */
    private static final String SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

    private final TotpService totpService = new TotpService();

    @Test
    void matchesRfc6238Vectors() {
        assertEquals(OptionalLong.of(1), totpService.matchingStep(SECRET, "287082", 59));
        assertEquals(OptionalLong.of(37037036), totpService.matchingStep(SECRET, "081804", 1_111_111_109L));
        assertEquals(OptionalLong.of(37037037), totpService.matchingStep(SECRET, "050471", 1_111_111_111L));
        assertEquals(OptionalLong.of(41152263), totpService.matchingStep(SECRET, "005924", 1_234_567_890L));
        assertEquals(OptionalLong.of(66666666), totpService.matchingStep(SECRET, "279037", 2_000_000_000L));
    }

    @Test
    void rejectsWrongOrMalformedCode() {
        assertTrue(totpService.matchingStep(SECRET, "000000", 59).isEmpty());
        assertTrue(totpService.matchingStep(SECRET, "28708", 59).isEmpty());
        assertTrue(totpService.matchingStep(SECRET, "abcdef", 59).isEmpty());
        assertTrue(totpService.matchingStep("", "287082", 59).isEmpty());
    }

    @Test
    void rejectsIllegalBase32AndEmptyDecodedKey() {
        // 非法字符必须显式失败；合法但解出空密钥时 HMAC 初始化异常同样按失败处理，绝不放行
        assertTrue(totpService.matchingStep("!!!!", "123456", 59).isEmpty());
        assertTrue(totpService.matchingStep("A", "123456", 59).isEmpty());
    }

    @Test
    void skipsNegativeStepBesideEpoch() {
        // epoch=29 时 counter=0，前一步为 -1 应被跳过；验证码属于下一步时仍能命中
        assertEquals(OptionalLong.of(1), totpService.matchingStep(SECRET, "287082", 29));
    }

    @Test
    void otpauthUriDefaultsBlankIssuerAndAccount() {
        String uri = totpService.otpauthUri("  ", null, SECRET);
        assertTrue(uri.startsWith("otpauth://totp/KeyDom%3Auser?"));
        assertTrue(uri.contains("issuer=KeyDom"));
    }

    @Test
    void generatedSecretIsRandomBase32() {
        String first = totpService.generateSecret();
        String second = totpService.generateSecret();
        assertEquals(32, first.length());
        assertTrue(first.matches("[A-Z2-7]+"), "密钥必须只含 Base32 字符：" + first);
        assertNotEquals(first, second, "每次生成的密钥必须不同");
    }

    @Test
    void otpauthUriCarriesIssuerSecretAndParameters() {
        String uri = totpService.otpauthUri("键域 KeyDom", "alice", SECRET);
        assertTrue(uri.startsWith("otpauth://totp/"));
        assertTrue(uri.contains("secret=" + SECRET));
        assertTrue(uri.contains("issuer=%E9%94%AE%E5%9F%9F%20KeyDom"));
        assertTrue(uri.contains("digits=6"));
        assertTrue(uri.contains("period=30"));
    }
}
