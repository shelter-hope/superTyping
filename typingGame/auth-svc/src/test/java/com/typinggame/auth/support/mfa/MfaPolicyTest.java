package com.typinggame.auth.support.mfa;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * MFA 强制策略：角色白名单大小写/空格归一、空配置不强制、签发者回退与恢复码数量夹取。
 */
class MfaPolicyTest {

    @Test
    void requiredRolesAreNormalized() {
        MfaPolicy policy = new MfaPolicy(" ADMIN , ,Content_Reviewer ", null, 8);

        assertTrue(policy.isRequired("admin"));
        assertTrue(policy.isRequired(" ADMIN "));
        assertTrue(policy.isRequired("content_reviewer"));
        assertFalse(policy.isRequired("user"));
        assertFalse(policy.isRequired(null));
        assertFalse(policy.isRequired("  "));
    }

    @Test
    void emptyConfigurationKeepsMfaOptional() {
        MfaPolicy policy = new MfaPolicy("", null, 8);
        assertFalse(policy.isRequired("admin"));
    }

    @Test
    void issuerFallsBackToDefault() {
        assertEquals("键域 KeyDom", new MfaPolicy(null, " ", 8).issuer());
        assertEquals("Issuer", new MfaPolicy(null, " Issuer ", 8).issuer());
    }

    @Test
    void recoveryCodeCountIsClamped() {
        assertEquals(4, new MfaPolicy(null, null, 2).recoveryCodeCount());
        assertEquals(10, new MfaPolicy(null, null, 20).recoveryCodeCount());
        assertEquals(8, new MfaPolicy(null, null, 8).recoveryCodeCount());
    }
}
