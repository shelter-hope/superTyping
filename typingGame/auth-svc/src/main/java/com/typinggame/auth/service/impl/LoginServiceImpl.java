package com.typinggame.auth.service.impl;

import com.typinggame.auth.entity.AuthCredential;
import com.typinggame.auth.repository.AuthCredentialRepository;
import com.typinggame.auth.service.LoginService;
import com.typinggame.auth.service.TokenService;
import com.typinggame.auth.support.client.UserProfileClient;
import com.typinggame.auth.support.security.LoginAttemptGuard;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.auth.TokenResponseDTO;
import com.typinggame.dto.auth.UserLoginDTO;
import com.typinggame.dto.user.UserDTO;
import com.typinggame.dto.user.UserProfileDTO;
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

    public LoginServiceImpl(AuthCredentialRepository credentialRepository,
                            BCryptPasswordEncoder passwordEncoder,
                            UserProfileClient userProfileClient,
                            TokenService tokenService,
                            LoginAttemptGuard loginAttemptGuard) {
        this.credentialRepository = credentialRepository;
        this.passwordEncoder = passwordEncoder;
        this.userProfileClient = userProfileClient;
        this.tokenService = tokenService;
        this.loginAttemptGuard = loginAttemptGuard;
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

        loginAttemptGuard.clear(username);
        credential.setLastLoginAt(new Date());
        credentialRepository.save(credential);
        // user_info.last_login_time 旁路刷新：尽力调用，失败仅 warn，不阻断登录
        userProfileClient.touchLastLogin(profile.getUserId());

        return tokenService.generateTokenResponse(profile.getUserId(), profile.getRole(), profile,
                credential.requiresPasswordChange());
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
