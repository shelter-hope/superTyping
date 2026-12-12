package com.typinggame.auth.service.impl;

import com.typinggame.auth.entity.AuthCredential;
import com.typinggame.auth.repository.AuthCredentialRepository;
import com.typinggame.auth.support.client.UserProfileClient;
import com.typinggame.auth.support.mfa.MfaPolicy;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.common.security.JwtTokenProvider;
import com.typinggame.common.security.TokenRevocationService;
import com.typinggame.dto.auth.TokenResponseDTO;
import com.typinggame.dto.user.UserDTO;
import com.typinggame.dto.user.UserProfileDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 刷新令牌契约：类型/吊销/账号三重校验、禁用与缺失用户的 fail-closed、
 * 改密与 MFA 受限标记在续签时的透传，以及登出对双令牌的吊销。
 */
@ExtendWith(MockitoExtension.class)
class TokenServiceImplTest {

    @Mock
    private JwtTokenProvider jwtTokenProvider;
    @Mock
    private TokenRevocationService tokenRevocationService;
    @Mock
    private UserProfileClient userProfileClient;
    @Mock
    private AuthCredentialRepository credentialRepository;
    @Mock
    private MfaPolicy mfaPolicy;

    @InjectMocks
    private TokenServiceImpl service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "jwtExpiration", 1_000L);
        ReflectionTestUtils.setField(service, "jwtRefreshExpiration", 2_000L);
    }

    @Test
    void refreshRejectsInvalidToken() {
        when(jwtTokenProvider.validateToken("bad")).thenReturn(false);

        assertThatThrownBy(() -> service.refreshToken("bad"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("无效的刷新令牌");
    }

    @Test
    void refreshRejectsNonRefreshTokenType() {
        when(jwtTokenProvider.validateToken("token")).thenReturn(true);
        when(jwtTokenProvider.getTokenType("token")).thenReturn("access");

        assertThatThrownBy(() -> service.refreshToken("token"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("无效的刷新令牌");
    }

    @Test
    void refreshRejectsRevokedToken() {
        when(jwtTokenProvider.validateToken("token")).thenReturn(true);
        when(jwtTokenProvider.getTokenType("token")).thenReturn("refresh");
        when(tokenRevocationService.isRevoked("token")).thenReturn(true);

        assertThatThrownBy(() -> service.refreshToken("token"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("无效的刷新令牌");
    }

    @Test
    void refreshRejectsRevokedUser() {
        when(jwtTokenProvider.validateToken("token")).thenReturn(true);
        when(jwtTokenProvider.getTokenType("token")).thenReturn("refresh");
        when(tokenRevocationService.isRevoked("token")).thenReturn(false);
        when(jwtTokenProvider.getUserIdFromToken("token")).thenReturn(7);
        when(tokenRevocationService.isUserRevoked(7)).thenReturn(true);

        assertThatThrownBy(() -> service.refreshToken("token"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("账号已注销");
    }

    @Test
    void refreshRejectsMissingProfile() {
        when(jwtTokenProvider.validateToken("token")).thenReturn(true);
        when(jwtTokenProvider.getTokenType("token")).thenReturn("refresh");
        when(tokenRevocationService.isRevoked("token")).thenReturn(false);
        when(jwtTokenProvider.getUserIdFromToken("token")).thenReturn(7);
        when(tokenRevocationService.isUserRevoked(7)).thenReturn(false);
        when(userProfileClient.getById(7)).thenReturn(null);

        assertThatThrownBy(() -> service.refreshToken("token"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("用户不存在");
    }

    @Test
    void refreshRejectsDisabledUser() {
        when(jwtTokenProvider.validateToken("token")).thenReturn(true);
        when(jwtTokenProvider.getTokenType("token")).thenReturn("refresh");
        when(tokenRevocationService.isRevoked("token")).thenReturn(false);
        when(jwtTokenProvider.getUserIdFromToken("token")).thenReturn(7);
        when(tokenRevocationService.isUserRevoked(7)).thenReturn(false);
        UserProfileDTO profile = profile(7, "user");
        profile.setEnabled(false);
        when(userProfileClient.getById(7)).thenReturn(profile);

        assertThatThrownBy(() -> service.refreshToken("token"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("账号已被禁用，请联系管理员");
    }

    @Test
    void refreshCarriesPasswordChangeAndMfaFlags() {
        when(jwtTokenProvider.validateToken("token")).thenReturn(true);
        when(jwtTokenProvider.getTokenType("token")).thenReturn("refresh");
        when(tokenRevocationService.isRevoked("token")).thenReturn(false);
        when(jwtTokenProvider.getUserIdFromToken("token")).thenReturn(7);
        when(tokenRevocationService.isUserRevoked(7)).thenReturn(false);
        when(userProfileClient.getById(7)).thenReturn(profile(7, "admin"));
        AuthCredential credential = new AuthCredential();
        credential.setMustChangePassword(true);
        credential.setMfaEnabled(false);
        when(credentialRepository.findByUserId(7)).thenReturn(Optional.of(credential));
        when(mfaPolicy.isRequired("admin")).thenReturn(true);
        when(jwtTokenProvider.generateToken(7, "admin", true, true)).thenReturn("access");
        when(jwtTokenProvider.generateRefreshToken(7, "admin", true, true)).thenReturn("refresh");

        TokenResponseDTO response = service.refreshToken("token");

        assertThat(response.getAccessToken()).isEqualTo("access");
        assertThat(response.getRefreshToken()).isEqualTo("refresh");
        assertThat(response.getExpiresIn()).isEqualTo(1_000L);
        assertThat(response.getRefreshExpiresIn()).isEqualTo(2_000L);
        assertThat(response.getTokenType()).isEqualTo("Bearer");
        assertThat(response.getMustChangePassword()).isTrue();
        assertThat(response.getUser().getUserId()).isEqualTo(7);
        assertThat(response.getUser().getRole()).isEqualTo("admin");
    }

    @Test
    void refreshWithoutCredentialSkipsRestrictedFlags() {
        when(jwtTokenProvider.validateToken("token")).thenReturn(true);
        when(jwtTokenProvider.getTokenType("token")).thenReturn("refresh");
        when(tokenRevocationService.isRevoked("token")).thenReturn(false);
        when(jwtTokenProvider.getUserIdFromToken("token")).thenReturn(7);
        when(tokenRevocationService.isUserRevoked(7)).thenReturn(false);
        when(userProfileClient.getById(7)).thenReturn(profile(7, "user"));
        when(credentialRepository.findByUserId(7)).thenReturn(Optional.empty());
        when(jwtTokenProvider.generateToken(7, "user", false, false)).thenReturn("access");
        when(jwtTokenProvider.generateRefreshToken(7, "user", false, false)).thenReturn("refresh");

        TokenResponseDTO response = service.refreshToken("token");

        assertThat(response.getMustChangePassword()).isFalse();
        verify(mfaPolicy, never()).isRequired("user");
    }

    @Test
    void refreshSkipsMfaEnrollmentWhenAlreadyEnabled() {
        when(jwtTokenProvider.validateToken("token")).thenReturn(true);
        when(jwtTokenProvider.getTokenType("token")).thenReturn("refresh");
        when(tokenRevocationService.isRevoked("token")).thenReturn(false);
        when(jwtTokenProvider.getUserIdFromToken("token")).thenReturn(7);
        when(tokenRevocationService.isUserRevoked(7)).thenReturn(false);
        when(userProfileClient.getById(7)).thenReturn(profile(7, "admin"));
        AuthCredential credential = new AuthCredential();
        credential.setMustChangePassword(false);
        credential.setMfaEnabled(true);
        when(credentialRepository.findByUserId(7)).thenReturn(Optional.of(credential));
        when(jwtTokenProvider.generateToken(7, "admin", false, false)).thenReturn("access");
        when(jwtTokenProvider.generateRefreshToken(7, "admin", false, false)).thenReturn("refresh");

        service.refreshToken("token");

        verify(mfaPolicy, never()).isRequired("admin");
    }

    @Test
    void logoutRevokesBothTokens() {
        service.logout("access", "refresh");

        verify(tokenRevocationService).revoke("access");
        verify(tokenRevocationService).revoke("refresh");
    }

    @Test
    void toUserDTOMapsProfileFieldsAndFallsBackToUserRole() {
        UserDTO mapped = service.toUserDTO(profile(7, "admin"));
        assertThat(mapped.getUserId()).isEqualTo(7);
        assertThat(mapped.getUsername()).isEqualTo("tester");
        assertThat(mapped.getNickname()).isEqualTo("昵称");
        assertThat(mapped.getAvatar()).isEqualTo("/avatar.png");
        assertThat(mapped.getRole()).isEqualTo("admin");

        UserDTO fallback = service.toUserDTO(null);
        assertThat(fallback.getRole()).isEqualTo("user");
        assertThat(fallback.getUserId()).isNull();
    }

    @Test
    void generateResponseKeepsUserIdWhenProfileMissing() {
        when(jwtTokenProvider.generateToken(9, "user", false, false)).thenReturn("access");
        when(jwtTokenProvider.generateRefreshToken(9, "user", false, false)).thenReturn("refresh");

        TokenResponseDTO response = service.generateTokenResponse(9, "user", null, false, false);

        assertThat(response.getUser().getUserId()).isEqualTo(9);
        assertThat(response.getUser().getRole()).isEqualTo("user");
    }

    private static UserProfileDTO profile(Integer userId, String role) {
        UserProfileDTO profile = new UserProfileDTO();
        profile.setUserId(userId);
        profile.setUsername("tester");
        profile.setNickname("昵称");
        profile.setAvatar("/avatar.png");
        profile.setRole(role);
        profile.setEnabled(true);
        return profile;
    }
}
