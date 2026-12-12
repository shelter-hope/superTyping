package com.typinggame.auth.service.impl;

import com.typinggame.auth.entity.AuthCredential;
import com.typinggame.auth.repository.AuthCredentialRepository;
import com.typinggame.auth.support.client.AccountDeletionRemoteClient;
import com.typinggame.auth.support.client.UserAuditClient;
import com.typinggame.auth.support.client.UserProfileClient;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.common.security.TokenRevocationService;
import com.typinggame.dto.audit.UserAuditAction;
import com.typinggame.dto.auth.DeleteAccountDTO;
import com.typinggame.dto.user.UserProfileDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountDeletionServiceImplTest {

    @Mock
    private AuthCredentialRepository credentialRepository;
    @Mock
    private AccountLocalCleanupService localCleanupService;
    @Mock
    private BCryptPasswordEncoder passwordEncoder;
    @Mock
    private UserProfileClient userProfileClient;
    @Mock
    private AccountDeletionRemoteClient remoteClient;
    @Mock
    private TokenRevocationService tokenRevocationService;
    @Mock
    private UserAuditClient userAuditClient;

    private AccountDeletionServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AccountDeletionServiceImpl(credentialRepository, localCleanupService, passwordEncoder,
                userProfileClient, remoteClient, tokenRevocationService, userAuditClient);
    }

    @Test
    void deletesCredentialAndRevokesTokensWhenAllServicesSucceed() {
        AuthCredential credential = credential();
        when(credentialRepository.findByUserId(7)).thenReturn(Optional.of(credential));
        when(userProfileClient.getById(7)).thenReturn(UserProfileDTO.builder().userId(7).username("alice").build());
        when(passwordEncoder.matches("secret", "hash")).thenReturn(true);
        when(remoteClient.deleteRemoteData(7)).thenReturn(List.of());

        service.deleteAccount(7, dto("secret", "alice"));

        verify(localCleanupService).cleanup(7, credential);
        verify(tokenRevocationService).revokeUser(eq(7), any());
        verify(userAuditClient).record(argThat(event ->
                event.getUserId() == 7
                        && event.getAction() == UserAuditAction.ACCOUNT_DELETE
                        && Boolean.TRUE.equals(event.getSuccess())));
    }

    @Test
    void keepsAccountWhenRemoteCleanupFails() {
        when(credentialRepository.findByUserId(7)).thenReturn(Optional.of(credential()));
        when(userProfileClient.getById(7)).thenReturn(UserProfileDTO.builder().userId(7).username("alice").build());
        when(passwordEncoder.matches("secret", "hash")).thenReturn(true);
        when(remoteClient.deleteRemoteData(7)).thenReturn(List.of("chat-svc"));

        assertThatThrownBy(() -> service.deleteAccount(7, dto("secret", "alice")))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(503);

        verifyNoInteractions(localCleanupService);
        verifyNoInteractions(tokenRevocationService);
        verify(userAuditClient).record(argThat(event ->
                event.getAction() == UserAuditAction.ACCOUNT_DELETE
                        && Boolean.FALSE.equals(event.getSuccess())));
    }

    @Test
    void rejectsConfirmTextMismatch() {
        when(credentialRepository.findByUserId(7)).thenReturn(Optional.of(credential()));
        when(userProfileClient.getById(7)).thenReturn(UserProfileDTO.builder().userId(7).username("alice").build());

        assertThatThrownBy(() -> service.deleteAccount(7, dto("secret", "bob")))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(400);

        verifyNoInteractions(remoteClient);
    }

    @Test
    void rejectsWrongPassword() {
        when(credentialRepository.findByUserId(7)).thenReturn(Optional.of(credential()));
        when(userProfileClient.getById(7)).thenReturn(UserProfileDTO.builder().userId(7).username("alice").build());
        when(passwordEncoder.matches("bad", "hash")).thenReturn(false);

        assertThatThrownBy(() -> service.deleteAccount(7, dto("bad", "alice")))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(400);

        verifyNoInteractions(remoteClient);
    }

    private static AuthCredential credential() {
        AuthCredential credential = new AuthCredential();
        credential.setUserId(7);
        credential.setPasswordHash("hash");
        return credential;
    }

    private static DeleteAccountDTO dto(String password, String confirmText) {
        DeleteAccountDTO dto = new DeleteAccountDTO();
        dto.setPassword(password);
        dto.setConfirmText(confirmText);
        return dto;
    }
}
