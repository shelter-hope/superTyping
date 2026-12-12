package com.typinggame.auth.service.impl;

import com.typinggame.auth.dto.MfaLoginRequest;
import com.typinggame.auth.entity.AuthCredential;
import com.typinggame.auth.repository.AuthCredentialRepository;
import com.typinggame.auth.service.LoginService;
import com.typinggame.auth.service.MfaService;
import com.typinggame.auth.service.TokenService;
import com.typinggame.auth.support.client.UserProfileClient;
import com.typinggame.auth.support.mfa.MfaPolicy;
import com.typinggame.auth.support.security.LoginAttemptGuard;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.common.security.JwtTokenProvider;
import com.typinggame.common.security.TokenRevocationService;
import com.typinggame.dto.auth.TokenResponseDTO;
import com.typinggame.dto.auth.UserLoginDTO;
import com.typinggame.dto.user.UserDTO;
import com.typinggame.dto.user.UserProfileDTO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;

/**
 * 登录领域服务实现。
 * 身份链路：user-svc 按用户名解析档案（fail-closed）→ 本服务比对 auth_credential 哈希 → 签发双 token。
 * 入参校验与错误文案逐项对齐 user-svc 旧 AuthServiceImpl，保证前端无感切流。
 */
@Service
public class LoginServiceImpl implements LoginService {

    private final AuthCredentialRepository credentialRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final UserProfileClient userProfileClient;
    private final TokenService tokenService;
    private final LoginAttemptGuard loginAttemptGuard;
    private final MfaService mfaService;
    private final MfaPolicy mfaPolicy;
    private final JwtTokenProvider jwtTokenProvider;
    private final TokenRevocationService tokenRevocationService;

    @Value("${auth.mfa.challenge-ttl-seconds:300}")
    private long mfaChallengeTtlSeconds;

    public LoginServiceImpl(AuthCredentialRepository credentialRepository,
                            BCryptPasswordEncoder passwordEncoder,
                            UserProfileClient userProfileClient,
                            TokenService tokenService,
                            LoginAttemptGuard loginAttemptGuard,
                            MfaService mfaService,
                            MfaPolicy mfaPolicy,
                            JwtTokenProvider jwtTokenProvider,
                            TokenRevocationService tokenRevocationService) {
        this.credentialRepository = credentialRepository;
        this.passwordEncoder = passwordEncoder;
        this.userProfileClient = userProfileClient;
        this.tokenService = tokenService;
        this.loginAttemptGuard = loginAttemptGuard;
        this.mfaService = mfaService;
        this.mfaPolicy = mfaPolicy;
        this.jwtTokenProvider = jwtTokenProvider;
        this.tokenRevocationService = tokenRevocationService;
    }

    @Override
    @Transactional
    public TokenResponseDTO login(UserLoginDTO userLoginDTO) {
        String username = userLoginDTO.getUsername();
        if (username == null || username.trim().isEmpty()) {
            throw BusinessException.badRequest("用户名不能为空");
        }
        if (username.length() < 3 || username.length() > 50) {
            throw BusinessException.badRequest("用户名长度必须在3-50个字符之间");
        }

        // 先查锁定：命中冷却期直接 429，不再查用户与比对密码，避免被暴力撞库
        loginAttemptGuard.ensureNotLocked(username);

        // 用户存在性查证：404 → 账密错误；user-svc 不可用 → 客户端抛 500，登录失败而非静默放行
        UserProfileDTO profile;
        AuthCredential credential;
        try {
            profile = userProfileClient.getByUsername(username);
            if (profile == null) {
                throw BusinessException.unauthorized("用户名或密码错误");
            }
            credential = credentialRepository.findByUserId(profile.getUserId())
                    .orElseThrow(() -> BusinessException.unauthorized("用户名或密码错误"));
            if (!passwordEncoder.matches(userLoginDTO.getPassword(), credential.getPasswordHash())) {
                throw BusinessException.unauthorized("用户名或密码错误");
            }
        } catch (BusinessException exception) {
            // 只对「账密错误」计数；user-svc 故障、参数错误等不计入，避免误锁
            if (exception.getCode() == 401) {
                loginAttemptGuard.recordFailure(username);
                loginAttemptGuard.ensureNotLocked(username);
            }
            throw exception;
        }

        if (credential.isDisabled() || Boolean.FALSE.equals(profile.getEnabled())) {
            throw BusinessException.forbidden("账号已被禁用，请联系管理员");
        }

        // 已启用 MFA：密码只完成第一步，此时不清失败计数、不更新登录时间、不签发正式令牌
        if (credential.isMfaEnabled()) {
            return buildMfaChallenge(profile.getUserId(), username);
        }

        loginAttemptGuard.clear(username);
        credential.setLastLoginAt(new Date());
        credentialRepository.save(credential);
        // user_info.last_login_time 旁路刷新：尽力调用，失败仅 warn，不阻断登录
        userProfileClient.touchLastLogin(profile.getUserId());

        // 角色被策略要求 MFA 但尚未绑定：令牌带受限声明，过滤器只放行绑定流程
        boolean mfaEnrollmentRequired = mfaPolicy.isRequired(profile.getRole());
        return tokenService.generateTokenResponse(profile.getUserId(), profile.getRole(), profile,
                credential.requiresPasswordChange(), mfaEnrollmentRequired);
    }

    @Override
    @Transactional
    public TokenResponseDTO completeMfaLogin(MfaLoginRequest request) {
        String challengeToken = request == null ? null : request.getMfaToken();
        if (challengeToken == null || challengeToken.isBlank()) {
            throw BusinessException.unauthorized("登录凭证不能为空");
        }
        // 只接受本服务签发的 mfa_challenge 类型；access/refresh 令牌一律拒绝，避免绕过第二步
        if (!jwtTokenProvider.validateToken(challengeToken)
                || !"mfa_challenge".equals(jwtTokenProvider.getTokenType(challengeToken))
                || tokenRevocationService.isRevoked(challengeToken)) {
            throw BusinessException.unauthorized("登录凭证已失效，请重新登录");
        }

        Integer userId = jwtTokenProvider.getUserIdFromToken(challengeToken);
        UserProfileDTO profile = userProfileClient.getById(userId);
        if (profile == null) {
            throw BusinessException.unauthorized("用户名或密码错误");
        }
        String username = profile.getUsername() != null && !profile.getUsername().isBlank()
                ? profile.getUsername() : jwtTokenProvider.getUsernameFromToken(challengeToken);
        loginAttemptGuard.ensureNotLocked(username);

        AuthCredential credential = credentialRepository.findByUserId(userId)
                .orElseThrow(() -> BusinessException.unauthorized("用户名或密码错误"));
        if (!credential.isMfaEnabled()) {
            throw BusinessException.unauthorized("双因素认证未启用，请重新登录");
        }
        if (credential.isDisabled() || Boolean.FALSE.equals(profile.getEnabled())) {
            throw BusinessException.forbidden("账号已被禁用，请联系管理员");
        }

        try {
            if (!mfaService.verifyForLogin(credential, request.getCode())) {
                throw BusinessException.unauthorized("验证码错误或已过期");
            }
        } catch (BusinessException exception) {
            // 验证码错误与密码错误共享同一失败计数，避免绕过登录锁定策略
            if (exception.getCode() == 401) {
                loginAttemptGuard.recordFailure(username);
                loginAttemptGuard.ensureNotLocked(username);
            }
            throw exception;
        }

        loginAttemptGuard.clear(username);
        // 挑战令牌一次性：成功后立即吊销，防止同一次密码校验被重复用于换发令牌
        tokenRevocationService.revoke(challengeToken);
        credential.setLastLoginAt(new Date());
        credentialRepository.save(credential);
        userProfileClient.touchLastLogin(userId);

        return tokenService.generateTokenResponse(userId, profile.getRole(), profile,
                credential.requiresPasswordChange(), false);
    }

    /** 组装第一步响应：不含正式令牌，只含短期挑战令牌与有效期提示。 */
    private TokenResponseDTO buildMfaChallenge(Integer userId, String username) {
        TokenResponseDTO response = new TokenResponseDTO();
        response.setMfaRequired(true);
        response.setMfaToken(jwtTokenProvider.generateMfaChallengeToken(
                userId, username, mfaChallengeTtlSeconds * 1000));
        response.setTokenType("MfaChallenge");
        response.setExpiresIn(mfaChallengeTtlSeconds);
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDTO me(Integer userId) {
        UserProfileDTO profile = userProfileClient.getById(userId);
        if (profile == null) {
            throw BusinessException.notFound("用户不存在");
        }
        return tokenService.toUserDTO(profile);
    }
}
