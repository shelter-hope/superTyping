package com.typinggame.auth.service.impl;

import com.typinggame.auth.dto.MfaLoginRequest;
import com.typinggame.auth.entity.AuthCredential;
import com.typinggame.auth.repository.AuthCredentialRepository;
import com.typinggame.auth.service.MfaService;
import com.typinggame.auth.service.TokenService;
import com.typinggame.auth.support.client.UserProfileClient;
import com.typinggame.auth.support.mfa.MfaPolicy;
import com.typinggame.auth.support.security.LoginAttemptGuard;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.common.exception.ErrorCode;
import com.typinggame.common.security.JwtTokenProvider;
import com.typinggame.common.security.TokenRevocationService;
import com.typinggame.dto.auth.TokenResponseDTO;
import com.typinggame.dto.auth.UserLoginDTO;
import com.typinggame.dto.user.UserDTO;
import com.typinggame.dto.user.UserProfileDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 登录链路护栏：密码校验失败的锁定计数、MFA 第一步/第二步的状态机、
 * 挑战令牌一次性吊销，以及禁用/不存在用户的错误码不混淆。
 */
class LoginServiceImplTest {

    private final AuthCredentialRepository credentialRepository = mock(AuthCredentialRepository.class);
    private final BCryptPasswordEncoder passwordEncoder = mock(BCryptPasswordEncoder.class);
    private final UserProfileClient userProfileClient = mock(UserProfileClient.class);
    private final TokenService tokenService = mock(TokenService.class);
    private final LoginAttemptGuard loginAttemptGuard = mock(LoginAttemptGuard.class);
    private final MfaService mfaService = mock(MfaService.class);
    private final MfaPolicy mfaPolicy = mock(MfaPolicy.class);
    private final JwtTokenProvider jwtTokenProvider = mock(JwtTokenProvider.class);
    private final TokenRevocationService tokenRevocationService = mock(TokenRevocationService.class);
    private LoginServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new LoginServiceImpl(credentialRepository, passwordEncoder, userProfileClient, tokenService,
                loginAttemptGuard, mfaService, mfaPolicy, jwtTokenProvider, tokenRevocationService);
        ReflectionTestUtils.setField(service, "mfaChallengeTtlSeconds", 300L);
    }

    @Test
    void loginRejectsBlankAndOutOfRangeUsername() {
        assertEquals("用户名不能为空", assertThrows(BusinessException.class,
                () -> service.login(login(null, "pwd"))).getMessage());
        assertEquals("用户名不能为空", assertThrows(BusinessException.class,
                () -> service.login(login("   ", "pwd"))).getMessage());
        assertEquals("用户名长度必须在3-50个字符之间", assertThrows(BusinessException.class,
                () -> service.login(login("ab", "pwd"))).getMessage());
        assertEquals("用户名长度必须在3-50个字符之间", assertThrows(BusinessException.class,
                () -> service.login(login("x".repeat(51), "pwd"))).getMessage());
        verify(loginAttemptGuard, never()).ensureNotLocked(anyString());
    }

    @Test
    void loginCountsFailureAndRechecksLockWhenUserMissing() {
        when(userProfileClient.getByUsername("alice")).thenReturn(null);

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.login(login("alice", "pwd")));

        assertEquals(ErrorCode.UNAUTHORIZED.getCode(), error.getCode());
        assertEquals("用户名或密码错误", error.getMessage());
        verify(loginAttemptGuard).recordFailure("alice");
        // 首次校验 + 失败后复查，确保本轮失败没有触发冷却
        verify(loginAttemptGuard, times(2)).ensureNotLocked("alice");
    }

    @Test
    void loginCountsFailureWhenCredentialMissing() {
        when(userProfileClient.getByUsername("alice")).thenReturn(profile(7, "alice", "user", true));
        when(credentialRepository.findByUserId(7)).thenReturn(Optional.empty());

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.login(login("alice", "pwd")));

        assertEquals(401, error.getCode());
        verify(loginAttemptGuard).recordFailure("alice");
    }

    @Test
    void loginCountsFailureWhenPasswordMismatches() {
        AuthCredential credential = credential(false, false);
        when(userProfileClient.getByUsername("alice")).thenReturn(profile(7, "alice", "user", true));
        when(credentialRepository.findByUserId(7)).thenReturn(Optional.of(credential));
        when(passwordEncoder.matches("wrong", credential.getPasswordHash())).thenReturn(false);

        assertThrows(BusinessException.class, () -> service.login(login("alice", "wrong")));

        verify(loginAttemptGuard).recordFailure("alice");
        verify(credentialRepository, never()).save(any(AuthCredential.class));
    }

    @Test
    void loginDoesNotCountFailureForNonUnauthorizedBusinessErrors() {
        when(userProfileClient.getByUsername("alice"))
                .thenThrow(BusinessException.badRequest("参数错误"));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.login(login("alice", "pwd")));

        assertEquals(400, error.getCode());
        verify(loginAttemptGuard, never()).recordFailure(anyString());
    }

    @Test
    void loginRejectsDisabledCredentialOrProfile() {
        AuthCredential disabled = credential(true, false);
        when(userProfileClient.getByUsername("alice")).thenReturn(profile(7, "alice", "user", true));
        when(credentialRepository.findByUserId(7)).thenReturn(Optional.of(disabled));
        when(passwordEncoder.matches("pwd", disabled.getPasswordHash())).thenReturn(true);

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.login(login("alice", "pwd")));
        assertEquals(ErrorCode.FORBIDDEN.getCode(), error.getCode());
        assertEquals("账号已被禁用，请联系管理员", error.getMessage());

        AuthCredential active = credential(false, false);
        when(userProfileClient.getByUsername("bob")).thenReturn(profile(8, "bob", "user", false));
        when(credentialRepository.findByUserId(8)).thenReturn(Optional.of(active));
        when(passwordEncoder.matches("pwd", active.getPasswordHash())).thenReturn(true);
        assertThrows(BusinessException.class, () -> service.login(login("bob", "pwd")));
    }

    @Test
    void loginIssuesTokensAndRefreshesLastLoginOnSuccess() {
        AuthCredential credential = credential(false, false);
        credential.setMustChangePassword(true);
        UserProfileDTO profile = profile(7, "alice", "admin", true);
        TokenResponseDTO expected = new TokenResponseDTO();
        when(userProfileClient.getByUsername("alice")).thenReturn(profile);
        when(credentialRepository.findByUserId(7)).thenReturn(Optional.of(credential));
        when(passwordEncoder.matches("pwd", credential.getPasswordHash())).thenReturn(true);
        when(mfaPolicy.isRequired("admin")).thenReturn(true);
        when(tokenService.generateTokenResponse(7, "admin", profile, true, true)).thenReturn(expected);

        TokenResponseDTO response = service.login(login("alice", "pwd"));

        assertSame(expected, response);
        verify(loginAttemptGuard).clear("alice");
        assertNotNull(credential.getLastLoginAt());
        verify(credentialRepository).save(credential);
        verify(userProfileClient).touchLastLogin(7);
    }

    @Test
    void loginStopsAtMfaChallengeWithoutIssuingTokens() {
        AuthCredential credential = credential(false, true);
        when(userProfileClient.getByUsername("alice")).thenReturn(profile(7, "alice", "user", true));
        when(credentialRepository.findByUserId(7)).thenReturn(Optional.of(credential));
        when(passwordEncoder.matches("pwd", credential.getPasswordHash())).thenReturn(true);
        when(jwtTokenProvider.generateMfaChallengeToken(7, "alice", 300_000L)).thenReturn("challenge-token");

        TokenResponseDTO response = service.login(login("alice", "pwd"));

        assertTrue(response.getMfaRequired());
        assertEquals("challenge-token", response.getMfaToken());
        assertEquals("MfaChallenge", response.getTokenType());
        assertEquals(300, response.getExpiresIn());
        verify(tokenService, never()).generateTokenResponse(any(), any(), any(), anyBoolean(), anyBoolean());
        verify(loginAttemptGuard, never()).clear(anyString());
        verify(credentialRepository, never()).save(any(AuthCredential.class));
    }

    @Test
    void completeMfaLoginRejectsMissingToken() {
        assertEquals("登录凭证不能为空", assertThrows(BusinessException.class,
                () -> service.completeMfaLogin(null)).getMessage());
        assertEquals("登录凭证不能为空", assertThrows(BusinessException.class,
                () -> service.completeMfaLogin(mfa(null, "123456"))).getMessage());
        assertThrows(BusinessException.class, () -> service.completeMfaLogin(mfa("  ", "123456")));
    }

    @Test
    void completeMfaLoginRejectsTokenThatIsInvalidWrongTypeOrRevoked() {
        MfaLoginRequest request = mfa("challenge", "123456");
        when(jwtTokenProvider.validateToken("challenge")).thenReturn(false);
        assertEquals("登录凭证已失效，请重新登录", assertThrows(BusinessException.class,
                () -> service.completeMfaLogin(request)).getMessage());

        when(jwtTokenProvider.validateToken("challenge")).thenReturn(true);
        when(jwtTokenProvider.getTokenType("challenge")).thenReturn("access");
        assertThrows(BusinessException.class, () -> service.completeMfaLogin(request));

        when(jwtTokenProvider.getTokenType("challenge")).thenReturn("mfa_challenge");
        when(tokenRevocationService.isRevoked("challenge")).thenReturn(true);
        assertThrows(BusinessException.class, () -> service.completeMfaLogin(request));
    }

    @Test
    void completeMfaLoginRejectsUnknownProfile() {
        stubValidChallenge("challenge");
        when(userProfileClient.getById(7)).thenReturn(null);

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.completeMfaLogin(mfa("challenge", "123456")));
        assertEquals("用户名或密码错误", error.getMessage());
    }

    @Test
    void completeMfaLoginFallsBackToTokenUsernameWhenProfileMissesIt() {
        stubValidChallenge("challenge");
        UserProfileDTO profile = profile(7, null, "user", true);
        when(userProfileClient.getById(7)).thenReturn(profile);
        when(jwtTokenProvider.getUsernameFromToken("challenge")).thenReturn("alice");
        when(credentialRepository.findByUserId(7)).thenReturn(Optional.empty());

        assertThrows(BusinessException.class, () -> service.completeMfaLogin(mfa("challenge", "123456")));
        verify(loginAttemptGuard).ensureNotLocked("alice");
    }

    @Test
    void completeMfaLoginRejectsCredentialWithoutMfa() {
        stubValidChallenge("challenge");
        when(userProfileClient.getById(7)).thenReturn(profile(7, "alice", "user", true));
        when(credentialRepository.findByUserId(7)).thenReturn(Optional.of(credential(false, false)));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.completeMfaLogin(mfa("challenge", "123456")));
        assertEquals("双因素认证未启用，请重新登录", error.getMessage());
    }

    @Test
    void completeMfaLoginRejectsDisabledAccount() {
        stubValidChallenge("challenge");
        when(userProfileClient.getById(7)).thenReturn(profile(7, "alice", "user", false));
        when(credentialRepository.findByUserId(7)).thenReturn(Optional.of(credential(false, true)));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.completeMfaLogin(mfa("challenge", "123456")));
        assertEquals(ErrorCode.FORBIDDEN.getCode(), error.getCode());
    }

    @Test
    void completeMfaLoginCountsFailureWhenCodeIsWrong() {
        stubValidChallenge("challenge");
        AuthCredential credential = credential(false, true);
        when(userProfileClient.getById(7)).thenReturn(profile(7, "alice", "user", true));
        when(credentialRepository.findByUserId(7)).thenReturn(Optional.of(credential));
        when(mfaService.verifyForLogin(credential, "000000")).thenReturn(false);

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.completeMfaLogin(mfa("challenge", "000000")));

        assertEquals("验证码错误或已过期", error.getMessage());
        verify(loginAttemptGuard).recordFailure("alice");
        verify(tokenRevocationService, never()).revoke(anyString());
    }

    @Test
    void completeMfaLoginDoesNotCountNonUnauthorizedVerificationErrors() {
        stubValidChallenge("challenge");
        AuthCredential credential = credential(false, true);
        when(userProfileClient.getById(7)).thenReturn(profile(7, "alice", "user", true));
        when(credentialRepository.findByUserId(7)).thenReturn(Optional.of(credential));
        when(mfaService.verifyForLogin(credential, "123456"))
                .thenThrow(BusinessException.internalError("签名服务不可用"));

        assertEquals(500, assertThrows(BusinessException.class,
                () -> service.completeMfaLogin(mfa("challenge", "123456"))).getCode());
        verify(loginAttemptGuard, never()).recordFailure(anyString());
    }

    @Test
    void completeMfaLoginRevokesChallengeAndIssuesTokens() {
        stubValidChallenge("challenge");
        AuthCredential credential = credential(false, true);
        UserProfileDTO profile = profile(7, "alice", "admin", true);
        TokenResponseDTO expected = new TokenResponseDTO();
        when(userProfileClient.getById(7)).thenReturn(profile);
        when(credentialRepository.findByUserId(7)).thenReturn(Optional.of(credential));
        when(mfaService.verifyForLogin(credential, "123456")).thenReturn(true);
        when(tokenService.generateTokenResponse(7, "admin", profile, false, false)).thenReturn(expected);

        TokenResponseDTO response = service.completeMfaLogin(mfa("challenge", "123456"));

        assertSame(expected, response);
        verify(tokenRevocationService).revoke("challenge");
        verify(loginAttemptGuard).clear("alice");
        assertNotNull(credential.getLastLoginAt());
        verify(credentialRepository).save(credential);
        verify(userProfileClient).touchLastLogin(7);
    }

    @Test
    void meReturnsProfileDtoOrNotFound() {
        UserDTO dto = new UserDTO();
        UserProfileDTO profile = profile(7, "alice", "user", true);
        when(userProfileClient.getById(7)).thenReturn(profile);
        when(tokenService.toUserDTO(profile)).thenReturn(dto);
        when(userProfileClient.getById(8)).thenReturn(null);

        assertSame(dto, service.me(7));
        BusinessException error = assertThrows(BusinessException.class, () -> service.me(8));
        assertEquals(ErrorCode.NOT_FOUND.getCode(), error.getCode());
    }

    private void stubValidChallenge(String token) {
        when(jwtTokenProvider.validateToken(token)).thenReturn(true);
        when(jwtTokenProvider.getTokenType(token)).thenReturn("mfa_challenge");
        when(tokenRevocationService.isRevoked(token)).thenReturn(false);
        when(jwtTokenProvider.getUserIdFromToken(token)).thenReturn(7);
    }

    private UserLoginDTO login(String username, String password) {
        UserLoginDTO dto = new UserLoginDTO();
        dto.setUsername(username);
        dto.setPassword(password);
        return dto;
    }

    private MfaLoginRequest mfa(String token, String code) {
        MfaLoginRequest request = new MfaLoginRequest();
        request.setMfaToken(token);
        request.setCode(code);
        return request;
    }

    private UserProfileDTO profile(Integer userId, String username, String role, boolean enabled) {
        return UserProfileDTO.builder()
                .userId(userId)
                .username(username)
                .role(role)
                .enabled(enabled)
                .build();
    }

    private AuthCredential credential(boolean disabled, boolean mfaEnabled) {
        AuthCredential credential = new AuthCredential();
        credential.setUserId(7);
        credential.setPasswordHash("hash");
        credential.setStatus(disabled ? AuthCredential.STATUS_DISABLED : AuthCredential.STATUS_ACTIVE);
        credential.setMfaEnabled(mfaEnabled);
        credential.setMustChangePassword(false);
        return credential;
    }
}
