package com.typinggame.auth.service.impl;

import com.typinggame.auth.entity.AuthCredential;
import com.typinggame.auth.repository.AuthCredentialRepository;
import com.typinggame.auth.service.TokenService;
import com.typinggame.auth.support.audit.UserAuditRecorder;
import com.typinggame.auth.support.client.UserProfileClient;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.audit.UserAuditEventDTO;
import com.typinggame.dto.auth.ChangePasswordDTO;
import com.typinggame.dto.auth.TokenResponseDTO;
import com.typinggame.dto.auth.UserRegisterDTO;
import com.typinggame.dto.user.UserProfileDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 注册/改密契约：重名预检、凭证失败补偿删除用户、改密旧密校验与确认一致性、审计上报。
 */
class RegisterServiceImplTest {

    private AuthCredentialRepository credentialRepository;
    private BCryptPasswordEncoder passwordEncoder;
    private UserProfileClient userProfileClient;
    private TokenService tokenService;
    private UserAuditRecorder userAuditRecorder;
    private RegisterServiceImpl service;

    @BeforeEach
    void setUp() {
        credentialRepository = mock(AuthCredentialRepository.class);
        passwordEncoder = mock(BCryptPasswordEncoder.class);
        userProfileClient = mock(UserProfileClient.class);
        tokenService = mock(TokenService.class);
        userAuditRecorder = mock(UserAuditRecorder.class);
        service = new RegisterServiceImpl(credentialRepository, passwordEncoder, userProfileClient,
                tokenService, userAuditRecorder);
    }

    @Test
    void registerRejectsExistingUsername() {
        when(userProfileClient.getByUsername("alice")).thenReturn(new UserProfileDTO());
        UserRegisterDTO request = registerRequest("alice");

        assertEquals(400, assertThrows(BusinessException.class, () -> service.register(request)).getCode());
        verify(userProfileClient, never()).createUser(any(), any());
    }

    @Test
    void registerCreatesCredentialAndReturnsTokens() {
        UserProfileDTO profile = profile(9, "USER");
        when(userProfileClient.getByUsername("alice")).thenReturn(null);
        when(userProfileClient.createUser("alice", "Alice")).thenReturn(profile);
        when(passwordEncoder.encode("secret")).thenReturn("hash");
        TokenResponseDTO tokens = new TokenResponseDTO();
        when(tokenService.generateTokenResponse(9, "USER", profile, false)).thenReturn(tokens);

        assertSame(tokens, service.register(registerRequest("alice")));

        ArgumentCaptor<AuthCredential> credential = ArgumentCaptor.forClass(AuthCredential.class);
        verify(credentialRepository).save(credential.capture());
        assertEquals(9, credential.getValue().getUserId());
        assertEquals("hash", credential.getValue().getPasswordHash());
        assertFalse(credential.getValue().getMustChangePassword());
        assertFalse(credential.getValue().getMfaEnabled());
    }

    @Test
    void registerCompensatesWhenCredentialConflicts() {
        UserProfileDTO profile = profile(9, "USER");
        when(userProfileClient.createUser("alice", "Alice")).thenReturn(profile);
        when(passwordEncoder.encode("secret")).thenReturn("hash");
        when(credentialRepository.save(any(AuthCredential.class)))
                .thenThrow(new DataIntegrityViolationException("dup"));

        assertEquals(400, assertThrows(BusinessException.class,
                () -> service.register(registerRequest("alice"))).getCode());
        verify(userProfileClient).deleteUser(9);
        verify(tokenService, never()).generateTokenResponse(any(), any(), any(), anyBoolean());
    }

    @Test
    void registerCompensatesAndRethrowsRuntimeFailure() {
        UserProfileDTO profile = profile(9, "USER");
        when(userProfileClient.createUser("alice", "Alice")).thenReturn(profile);
        when(passwordEncoder.encode("secret")).thenReturn("hash");
        IllegalStateException failure = new IllegalStateException("db down");
        when(credentialRepository.save(any(AuthCredential.class))).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> service.register(registerRequest("alice"))));
        verify(userProfileClient).deleteUser(9);
    }

    @Test
    void changePasswordRejectsUnknownUserOrWrongOldPassword() {
        when(credentialRepository.findByUserId(1)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(BusinessException.class,
                () -> service.changePassword(1, passwordRequest("old", "new", "new"))).getCode());

        AuthCredential credential = credential("hash");
        when(credentialRepository.findByUserId(2)).thenReturn(Optional.of(credential));
        when(passwordEncoder.matches("bad", "hash")).thenReturn(false);
        assertEquals(400, assertThrows(BusinessException.class,
                () -> service.changePassword(2, passwordRequest("bad", "new", "new"))).getCode());
        verify(credentialRepository, never()).save(any());
    }

    @Test
    void changePasswordRejectsConfirmationMismatch() {
        when(credentialRepository.findByUserId(2)).thenReturn(Optional.of(credential("hash")));
        when(passwordEncoder.matches("old", "hash")).thenReturn(true);

        assertEquals(400, assertThrows(BusinessException.class,
                () -> service.changePassword(2, passwordRequest("old", "new", "other"))).getCode());
    }

    @Test
    void changePasswordUpdatesCredentialAndAudits() {
        AuthCredential credential = credential("hash");
        when(credentialRepository.findByUserId(2)).thenReturn(Optional.of(credential));
        when(passwordEncoder.matches("old", "hash")).thenReturn(true);
        when(passwordEncoder.encode("new")).thenReturn("new-hash");

        assertTrue(service.changePassword(2, passwordRequest("old", "new", "new")));

        assertEquals("new-hash", credential.getPasswordHash());
        assertFalse(credential.getMustChangePassword());
        verify(credentialRepository).save(credential);
        verify(userAuditRecorder).record(any(UserAuditEventDTO.class));
    }

    private static UserRegisterDTO registerRequest(String username) {
        UserRegisterDTO request = new UserRegisterDTO();
        request.setUsername(username);
        request.setNickname("Alice");
        request.setPassword("secret");
        return request;
    }

    private static ChangePasswordDTO passwordRequest(String oldPassword, String newPassword, String confirm) {
        ChangePasswordDTO request = new ChangePasswordDTO();
        request.setOldPassword(oldPassword);
        request.setNewPassword(newPassword);
        request.setConfirmPassword(confirm);
        return request;
    }

    private static UserProfileDTO profile(int userId, String role) {
        UserProfileDTO profile = new UserProfileDTO();
        profile.setUserId(userId);
        profile.setRole(role);
        return profile;
    }

    private static AuthCredential credential(String hash) {
        AuthCredential credential = new AuthCredential();
        credential.setUserId(2);
        credential.setPasswordHash(hash);
        credential.setMustChangePassword(true);
        return credential;
    }
}
