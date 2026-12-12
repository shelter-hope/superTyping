package com.typinggame.auth.service.impl;

import com.typinggame.auth.dto.MfaRecoveryCodesDTO;
import com.typinggame.auth.dto.MfaStatusDTO;
import com.typinggame.auth.entity.AuthCredential;
import com.typinggame.auth.repository.AuthCredentialRepository;
import com.typinggame.auth.support.audit.UserAuditRecorder;
import com.typinggame.auth.support.client.UserProfileClient;
import com.typinggame.auth.support.mfa.MfaPolicy;
import com.typinggame.auth.support.mfa.MfaSecretCipher;
import com.typinggame.auth.support.mfa.TotpService;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.audit.UserAuditAction;
import com.typinggame.dto.user.UserProfileDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * MFA 领域服务契约：状态计算、启用落库、TOTP 重放拒绝、恢复码一次性与强制角色停用保护。
 * 依赖全部 Mock，不启动 Spring；验证码算法本身由 {@code TotpServiceTest} 守护。
 */
class MfaServiceImplTest {

    private static final Integer USER_ID = 7;

    private AuthCredentialRepository credentialRepository;
    private BCryptPasswordEncoder passwordEncoder;
    private TotpService totpService;
    private MfaSecretCipher secretCipher;
    private MfaPolicy mfaPolicy;
    private UserProfileClient userProfileClient;
    private UserAuditRecorder userAuditRecorder;
    private MfaServiceImpl service;

    @BeforeEach
    void setUp() {
        credentialRepository = mock(AuthCredentialRepository.class);
        passwordEncoder = mock(BCryptPasswordEncoder.class);
        totpService = mock(TotpService.class);
        secretCipher = mock(MfaSecretCipher.class);
        mfaPolicy = mock(MfaPolicy.class);
        userProfileClient = mock(UserProfileClient.class);
        userAuditRecorder = mock(UserAuditRecorder.class);
        service = new MfaServiceImpl(credentialRepository, passwordEncoder, totpService, secretCipher,
                mfaPolicy, userProfileClient, userAuditRecorder);
    }

    @Test
    void statusReportsEnabledRequiredAndRemainingRecoveryCodes() {
        AuthCredential credential = credential(true);
        credential.setMfaRecoveryCodes("hash-1\nhash-2");
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential));
        when(userProfileClient.getById(USER_ID)).thenReturn(profile("platform_admin"));
        when(mfaPolicy.isRequired("platform_admin")).thenReturn(true);

        MfaStatusDTO status = service.status(USER_ID);

        assertTrue(status.isEnabled());
        assertTrue(status.isRequired());
        assertEquals(2, status.getRecoveryCodesRemaining());
    }

    @Test
    void statusDegradesToNotRequiredWhenProfileUnavailable() {
        AuthCredential credential = credential(false);
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential));
        when(userProfileClient.getById(USER_ID)).thenThrow(new RuntimeException("user-svc down"));

        MfaStatusDTO status = service.status(USER_ID);

        assertFalse(status.isEnabled());
        assertFalse(status.isRequired());
        assertEquals(0, status.getRecoveryCodesRemaining());
    }

    @Test
    void enablePersistsRecoveryCodeHashesAndAudits() {
        AuthCredential credential = credential(false);
        credential.setMfaSecret("cipher-text");
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential));
        when(secretCipher.decrypt("cipher-text")).thenReturn("SECRET");
        when(totpService.matchingStep(eq("SECRET"), eq("123456"), anyLong()))
                .thenReturn(OptionalLong.of(100));
        when(mfaPolicy.recoveryCodeCount()).thenReturn(8);
        when(passwordEncoder.encode(anyString())).thenReturn("hash");

        MfaRecoveryCodesDTO result = service.enable(USER_ID, "123456");

        assertEquals(8, result.getRecoveryCodes().size());
        assertTrue(credential.isMfaEnabled());
        assertEquals(100L, credential.getMfaLastUsedStep());
        assertTrue(credential.getMfaRecoveryCodes().split("\n").length == 8);
        verify(credentialRepository).save(credential);
        verify(userAuditRecorder).record(any());
        verify(userAuditRecorder).record(org.mockito.ArgumentMatchers.argThat(event ->
                event.getAction() == UserAuditAction.MFA_ENABLE && Boolean.TRUE.equals(event.getSuccess())));
    }

    @Test
    void enableRejectsExpiredCodeWithoutEnabling() {
        AuthCredential credential = credential(false);
        credential.setMfaSecret("cipher-text");
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential));
        when(secretCipher.decrypt("cipher-text")).thenReturn("SECRET");
        when(totpService.matchingStep(eq("SECRET"), eq("000000"), anyLong()))
                .thenReturn(OptionalLong.empty());

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.enable(USER_ID, "000000"));

        assertEquals(400, exception.getCode());
        assertFalse(credential.isMfaEnabled());
        verify(credentialRepository, never()).save(credential);
    }

    @Test
    void verifyRejectsReplayedTotpStep() {
        AuthCredential credential = credential(true);
        credential.setMfaSecret("cipher-text");
        credential.setMfaLastUsedStep(100L);
        when(secretCipher.decrypt("cipher-text")).thenReturn("SECRET");
        when(totpService.matchingStep(eq("SECRET"), eq("123456"), anyLong()))
                .thenReturn(OptionalLong.of(100));

        assertFalse(service.verifyForLogin(credential, "123456"));
        verify(credentialRepository, never()).save(any());
    }

    @Test
    void verifyAcceptsFreshTotpStepAndAdvancesReplayMarker() {
        AuthCredential credential = credential(true);
        credential.setMfaSecret("cipher-text");
        credential.setMfaLastUsedStep(100L);
        when(secretCipher.decrypt("cipher-text")).thenReturn("SECRET");
        when(totpService.matchingStep(eq("SECRET"), eq("654321"), anyLong()))
                .thenReturn(OptionalLong.of(101));

        assertTrue(service.verifyForLogin(credential, "654321"));
        assertEquals(101L, credential.getMfaLastUsedStep());
        verify(credentialRepository).save(credential);
    }

    @Test
    void verifyConsumesRecoveryCodeExactlyOnce() {
        AuthCredential credential = credential(true);
        credential.setMfaRecoveryCodes("hash-1\nhash-2");
        when(passwordEncoder.matches("ABCD1234", "hash-1")).thenReturn(false);
        when(passwordEncoder.matches("ABCD1234", "hash-2")).thenReturn(true);

        assertTrue(service.verifyForLogin(credential, "abcd-1234"));
        assertEquals("hash-1", credential.getMfaRecoveryCodes());

        when(passwordEncoder.matches("ABCD1234", "hash-1")).thenReturn(false);
        assertFalse(service.verifyForLogin(credential, "abcd-1234"));
    }

    @Test
    void disableRejectedForRequiredRole() {
        AuthCredential credential = credential(true);
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential));
        when(passwordEncoder.matches("secret", credential.getPasswordHash())).thenReturn(true);
        when(userProfileClient.getById(USER_ID)).thenReturn(profile("platform_admin"));
        when(mfaPolicy.isRequired("platform_admin")).thenReturn(true);

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.disable(USER_ID, "secret", "123456"));

        assertEquals(409, exception.getCode());
        assertTrue(credential.isMfaEnabled());
        verify(credentialRepository, never()).save(credential);
    }

    @Test
    void disableClearsAllMfaStateAfterVerification() {
        AuthCredential credential = credential(true);
        credential.setMfaSecret("cipher-text");
        credential.setMfaRecoveryCodes("hash-1");
        credential.setMfaLastUsedStep(100L);
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential));
        when(passwordEncoder.matches("secret", credential.getPasswordHash())).thenReturn(true);
        when(userProfileClient.getById(USER_ID)).thenReturn(profile("user"));
        when(secretCipher.decrypt("cipher-text")).thenReturn("SECRET");
        when(totpService.matchingStep(eq("SECRET"), eq("123456"), anyLong()))
                .thenReturn(OptionalLong.of(101));

        service.disable(USER_ID, "secret", "123456");

        assertFalse(credential.isMfaEnabled());
        assertNull(credential.getMfaSecret());
        assertNull(credential.getMfaRecoveryCodes());
        assertNull(credential.getMfaEnabledAt());
        assertNull(credential.getMfaLastUsedStep());
        verify(userAuditRecorder).record(org.mockito.ArgumentMatchers.argThat(event ->
                event.getAction() == UserAuditAction.MFA_DISABLE));
    }

    @Test
    void statusFailsWhenCredentialMissing() {
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

        BusinessException exception = assertThrows(BusinessException.class, () -> service.status(USER_ID));

        assertEquals(404, exception.getCode());
    }

    @Test
    void beginSetupStoresEncryptedPendingSecretWithUsernameAccount() {
        AuthCredential credential = credential(false);
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential));
        when(totpService.generateSecret()).thenReturn("NEWSECRET");
        when(secretCipher.encrypt("NEWSECRET")).thenReturn("cipher-new");
        when(userProfileClient.getById(USER_ID)).thenReturn(profile("user"));
        when(mfaPolicy.issuer()).thenReturn("键域 KeyDom");
        when(totpService.otpauthUri("键域 KeyDom", "alice", "NEWSECRET")).thenReturn("otpauth://totp/alice");

        var setup = service.beginSetup(USER_ID);

        assertEquals("NEWSECRET", setup.getSecret());
        assertEquals("otpauth://totp/alice", setup.getOtpauthUri());
        // 绑定未确认前只落密文并保持 disabled，避免生成即生效
        assertEquals("cipher-new", credential.getMfaSecret());
        assertFalse(credential.isMfaEnabled());
        assertNull(credential.getMfaEnabledAt());
        assertNull(credential.getMfaLastUsedStep());
        assertNull(credential.getMfaRecoveryCodes());
        verify(credentialRepository).save(credential);
    }

    @Test
    void beginSetupFallsBackToUserIdAccountWhenProfileUnavailable() {
        AuthCredential credential = credential(false);
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential));
        when(totpService.generateSecret()).thenReturn("NEWSECRET");
        when(secretCipher.encrypt("NEWSECRET")).thenReturn("cipher-new");
        when(userProfileClient.getById(USER_ID)).thenThrow(new RuntimeException("down"));
        when(mfaPolicy.issuer()).thenReturn("键域 KeyDom");
        when(totpService.otpauthUri("键域 KeyDom", "user-7", "NEWSECRET")).thenReturn("otpauth://totp/user-7");

        assertEquals("otpauth://totp/user-7", service.beginSetup(USER_ID).getOtpauthUri());
    }

    @Test
    void beginSetupRejectsAlreadyEnabled() {
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential(true)));

        BusinessException exception = assertThrows(BusinessException.class, () -> service.beginSetup(USER_ID));

        assertEquals(409, exception.getCode());
        verify(credentialRepository, never()).save(any());
    }

    @Test
    void enableRejectsAlreadyEnabled() {
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential(true)));

        assertEquals(409, assertThrows(BusinessException.class,
                () -> service.enable(USER_ID, "123456")).getCode());
    }

    @Test
    void enableRejectsMissingSecret() {
        AuthCredential credential = credential(false);
        credential.setMfaSecret("  ");
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential));

        assertEquals(400, assertThrows(BusinessException.class,
                () -> service.enable(USER_ID, "123456")).getCode());
    }

    @Test
    void enableRejectsUndecryptableSecret() {
        AuthCredential credential = credential(false);
        credential.setMfaSecret("broken");
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential));
        when(secretCipher.decrypt("broken")).thenReturn(null);

        assertEquals(500, assertThrows(BusinessException.class,
                () -> service.enable(USER_ID, "123456")).getCode());
        assertFalse(credential.isMfaEnabled());
    }

    @Test
    void verifyFailsForMissingCredentialOrDisabledMfa() {
        assertFalse(service.verifyForLogin(null, "123456"));
        assertFalse(service.verifyForLogin(credential(false), "123456"));
    }

    @Test
    void verifyFailsWhenStoredSecretCannotBeDecrypted() {
        AuthCredential credential = credential(true);
        credential.setMfaSecret("broken");
        when(secretCipher.decrypt("broken")).thenReturn(null);

        assertFalse(service.verifyForLogin(credential, "123456"));
    }

    @Test
    void verifyRejectsShortRecoveryCode() {
        AuthCredential credential = credential(true);
        credential.setMfaRecoveryCodes("hash-1");

        assertFalse(service.verifyForLogin(credential, "AB-1"));
        verify(passwordEncoder, never()).matches(anyString(), anyString());
    }

    @Test
    void disableRejectsWhenMfaDisabled() {
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential(false)));

        assertEquals(400, assertThrows(BusinessException.class,
                () -> service.disable(USER_ID, "secret", "123456")).getCode());
    }

    @Test
    void disableRejectsWrongPasswordBeforeVerifyingCode() {
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential(true)));
        when(passwordEncoder.matches("wrong", "$2a$10$hash")).thenReturn(false);

        assertEquals(400, assertThrows(BusinessException.class,
                () -> service.disable(USER_ID, "wrong", "123456")).getCode());
        verify(userProfileClient, never()).getById(USER_ID);
    }

    @Test
    void disableRejectsInvalidCode() {
        AuthCredential credential = credential(true);
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential));
        when(passwordEncoder.matches("secret", "$2a$10$hash")).thenReturn(true);
        when(userProfileClient.getById(USER_ID)).thenReturn(profile("user"));
        when(secretCipher.decrypt(any())).thenReturn("SECRET");
        when(totpService.matchingStep(eq("SECRET"), eq("000000"), anyLong())).thenReturn(OptionalLong.empty());

        assertEquals(400, assertThrows(BusinessException.class,
                () -> service.disable(USER_ID, "secret", "000000")).getCode());
        assertTrue(credential.isMfaEnabled());
    }

    @Test
    void disableDegradesWhenProfileUnavailableAndVerificationPasses() {
        AuthCredential credential = credential(true);
        credential.setMfaSecret("cipher-text");
        when(credentialRepository.findByUserId(USER_ID)).thenReturn(Optional.of(credential));
        when(passwordEncoder.matches("secret", "$2a$10$hash")).thenReturn(true);
        when(userProfileClient.getById(USER_ID)).thenThrow(new RuntimeException("down"));
        when(secretCipher.decrypt("cipher-text")).thenReturn("SECRET");
        when(totpService.matchingStep(eq("SECRET"), eq("123456"), anyLong())).thenReturn(OptionalLong.of(101));

        service.disable(USER_ID, "secret", "123456");

        assertFalse(credential.isMfaEnabled());
        assertNull(credential.getMfaSecret());
        assertNull(credential.getMfaRecoveryCodes());
    }

    private AuthCredential credential(boolean mfaEnabled) {
        AuthCredential credential = new AuthCredential();
        credential.setUserId(USER_ID);
        credential.setPasswordHash("$2a$10$hash");
        credential.setMfaEnabled(mfaEnabled);
        return credential;
    }

    private UserProfileDTO profile(String role) {
        UserProfileDTO profile = new UserProfileDTO();
        profile.setUserId(USER_ID);
        profile.setUsername("alice");
        profile.setRole(role);
        profile.setEnabled(true);
        return profile;
    }
}
