package com.typinggame.auth.service.impl;

import com.typinggame.auth.entity.AuthCredential;
import com.typinggame.auth.repository.AuthCredentialRepository;
import com.typinggame.auth.service.TokenService;
import com.typinggame.auth.support.client.UserProfileClient;
import com.typinggame.auth.support.mfa.MfaPolicy;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.common.security.JwtTokenProvider;
import com.typinggame.common.security.TokenRevocationService;
import com.typinggame.dto.auth.TokenResponseDTO;
import com.typinggame.dto.user.UserDTO;
import com.typinggame.dto.user.UserProfileDTO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * 令牌领域服务实现：刷新/吊销/双 token 组装。
 * 与 user-svc 旧 AuthServiceImpl 行为逐项对齐（错误码、文案、字段），保证前端无感切流。
 */
@Service
public class TokenServiceImpl implements TokenService {

    private final JwtTokenProvider jwtTokenProvider;
    private final TokenRevocationService tokenRevocationService;
    private final UserProfileClient userProfileClient;
    private final AuthCredentialRepository credentialRepository;
    private final MfaPolicy mfaPolicy;

    @Value("${jwt.expiration:86400000}")
    private long jwtExpiration;

    @Value("${jwt.refresh-expiration:604800000}")
    private long jwtRefreshExpiration;

    public TokenServiceImpl(JwtTokenProvider jwtTokenProvider,
                            TokenRevocationService tokenRevocationService,
                            UserProfileClient userProfileClient,
                            AuthCredentialRepository credentialRepository,
                            MfaPolicy mfaPolicy) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.tokenRevocationService = tokenRevocationService;
        this.userProfileClient = userProfileClient;
        this.credentialRepository = credentialRepository;
        this.mfaPolicy = mfaPolicy;
    }

    @Override
    public TokenResponseDTO refreshToken(String refreshToken) {
        // 与旧实现一致：refresh 类型 + 未吊销 + 用户可用三重校验，任一失败统一 401
        if (!jwtTokenProvider.validateToken(refreshToken)
                || !"refresh".equals(jwtTokenProvider.getTokenType(refreshToken))
                || tokenRevocationService.isRevoked(refreshToken)) {
            throw BusinessException.unauthorized("无效的刷新令牌");
        }

        Integer userId = jwtTokenProvider.getUserIdFromToken(refreshToken);
        // 账号注销后 userId 级标记未过期前，拒绝用旧刷新令牌换取新 token
        if (tokenRevocationService.isUserRevoked(userId)) {
            throw BusinessException.unauthorized("账号已注销");
        }

        // 身份查证 fail-closed：用户被删/禁用则拒绝续签；角色取 user-svc 实时值（对齐旧实现的 DB 读取）
        UserProfileDTO profile = userProfileClient.getById(userId);
        if (profile == null) {
            throw BusinessException.notFound("用户不存在");
        }
        if (Boolean.FALSE.equals(profile.getEnabled())) {
            throw BusinessException.forbidden("账号已被禁用，请联系管理员");
        }

        // 受限状态取凭证库实时值：改密/绑定 MFA 后即便旧令牌仍有效，续签也会按最新状态刷新标记
        AuthCredential credential = credentialRepository.findByUserId(userId).orElse(null);
        boolean mustChangePassword = credential != null && credential.requiresPasswordChange();
        boolean mfaEnrollmentRequired = credential != null
                && !credential.isMfaEnabled()
                && mfaPolicy.isRequired(profile.getRole());
        return generateTokenResponse(userId, profile.getRole(), profile, mustChangePassword, mfaEnrollmentRequired);
    }

    @Override
    public void logout(String accessToken, String refreshToken) {
        tokenRevocationService.revoke(accessToken);
        tokenRevocationService.revoke(refreshToken);
    }

    @Override
    public TokenResponseDTO generateTokenResponse(Integer userId, String role, UserProfileDTO profile,
                                                  boolean mustChangePassword, boolean mfaEnrollmentRequired) {
        String accessToken = jwtTokenProvider.generateToken(userId, role, mustChangePassword, mfaEnrollmentRequired);
        String refreshToken = jwtTokenProvider.generateRefreshToken(userId, role, mustChangePassword,
                mfaEnrollmentRequired);

        TokenResponseDTO response = new TokenResponseDTO();
        response.setAccessToken(accessToken);
        response.setRefreshToken(refreshToken);
        response.setExpiresIn(jwtExpiration);
        response.setRefreshExpiresIn(jwtRefreshExpiration);
        response.setTokenType("Bearer");
        response.setMustChangePassword(mustChangePassword);
        UserDTO userDTO = toUserDTO(profile);
        // userId 以登录态为准（profile 降级缺失时也保证 user.userId 非空）
        userDTO.setUserId(userId);
        response.setUser(userDTO);
        return response;
    }

    @Override
    public UserDTO toUserDTO(UserProfileDTO profile) {
        UserDTO userDTO = new UserDTO();
        if (profile != null) {
            // 资料缺失字段留空即可，userId 必有；不放出 status/enabled 等敏感管理字段
            userDTO.setUserId(profile.getUserId());
            userDTO.setUsername(profile.getUsername());
            userDTO.setNickname(profile.getNickname());
            userDTO.setAvatar(profile.getAvatar());
            userDTO.setRole(profile.getRole());
        } else {
            userDTO.setRole("user");
        }
        return userDTO;
    }
}
