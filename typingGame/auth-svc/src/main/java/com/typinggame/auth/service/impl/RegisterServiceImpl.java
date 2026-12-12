package com.typinggame.auth.service.impl;

import com.typinggame.auth.entity.AuthCredential;
import com.typinggame.auth.repository.AuthCredentialRepository;
import com.typinggame.auth.service.RegisterService;
import com.typinggame.auth.service.TokenService;
import com.typinggame.auth.support.audit.UserAuditRecorder;
import com.typinggame.auth.support.client.UserProfileClient;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.audit.UserAuditAction;
import com.typinggame.dto.audit.UserAuditEventDTO;
import com.typinggame.dto.auth.ChangePasswordDTO;
import com.typinggame.dto.auth.TokenResponseDTO;
import com.typinggame.dto.auth.UserRegisterDTO;
import com.typinggame.dto.user.UserProfileDTO;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;

/**
 * 注册领域服务实现：跨服务两段式注册 + 失败补偿。
 * 顺序刻意为先建用户主数据（user-svc）后建凭证（auth-svc）：
 * userId 由 user-svc 自增分配，凭证必须挂靠已有 userId；凭证失败时补偿删除用户行，不留半注册账号。
 */
@Service
public class RegisterServiceImpl implements RegisterService {

    private final AuthCredentialRepository credentialRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final UserProfileClient userProfileClient;
    private final TokenService tokenService;
    private final UserAuditRecorder userAuditRecorder;

    public RegisterServiceImpl(AuthCredentialRepository credentialRepository,
                               BCryptPasswordEncoder passwordEncoder,
                               UserProfileClient userProfileClient,
                               TokenService tokenService,
                               UserAuditRecorder userAuditRecorder) {
        this.credentialRepository = credentialRepository;
        this.passwordEncoder = passwordEncoder;
        this.userProfileClient = userProfileClient;
        this.tokenService = tokenService;
        this.userAuditRecorder = userAuditRecorder;
    }

    @Override
    @Transactional
    public TokenResponseDTO register(UserRegisterDTO userRegisterDTO) {
        // 预检重名：常规路径直接 400，避免白走一次远端建用户
        if (userProfileClient.getByUsername(userRegisterDTO.getUsername()) != null) {
            throw BusinessException.badRequest("用户名已存在");
        }

        // user-svc 内部同事务完成：建 user_info 行（不写密码列）+ 注册初始化 + game-core bootstrap
        UserProfileDTO profile = userProfileClient.createUser(userRegisterDTO.getUsername(), userRegisterDTO.getNickname());

        try {
            AuthCredential credential = new AuthCredential();
            credential.setUserId(profile.getUserId());
            credential.setPasswordHash(passwordEncoder.encode(userRegisterDTO.getPassword()));
            credential.setStatus(AuthCredential.STATUS_ACTIVE);
            // 自主注册的密码由用户设置，不存在默认口令风险；显式置 false 以满足 NOT NULL 约束
            credential.setMustChangePassword(false);
            // 新账号默认未启用 MFA，避免 JPA 全字段插入时命中 NOT NULL
            credential.setMfaEnabled(false);
            Date now = new Date();
            credential.setCreateTime(now);
            credential.setUpdateTime(now);
            credentialRepository.save(credential);
        } catch (DataIntegrityViolationException e) {
            // 并发同名/同 userId 凭证冲突：补偿删除刚建的用户行后按重名处理
            userProfileClient.deleteUser(profile.getUserId());
            throw BusinessException.badRequest("用户名已存在");
        } catch (RuntimeException e) {
            // 凭证写入其余失败（DB 故障等）：同样补偿，避免 user-svc 残留无凭证账号
            userProfileClient.deleteUser(profile.getUserId());
            throw e;
        }

        return tokenService.generateTokenResponse(profile.getUserId(), profile.getRole(), profile, false);
    }

    @Override
    @Transactional
    public boolean changePassword(Integer userId, ChangePasswordDTO changePasswordDTO) {
        AuthCredential credential = credentialRepository.findByUserId(userId)
                .orElseThrow(() -> BusinessException.notFound("用户不存在"));

        if (!passwordEncoder.matches(changePasswordDTO.getOldPassword(), credential.getPasswordHash())) {
            throw BusinessException.badRequest("旧密码错误");
        }
        if (!changePasswordDTO.getNewPassword().equals(changePasswordDTO.getConfirmPassword())) {
            throw BusinessException.badRequest("新密码和确认密码不一致");
        }

        credential.setPasswordHash(passwordEncoder.encode(changePasswordDTO.getNewPassword()));
        // 改密成功即解除强制改密；客户端需重新登录换发无标记令牌，旧令牌仍带标记直至过期/吊销
        credential.setMustChangePassword(false);
        credential.setUpdateTime(new Date());
        credentialRepository.save(credential);
        // 审计在事务提交后上报，避免远端超时占用数据库事务；失败不影响改密结果
        userAuditRecorder.record(new UserAuditEventDTO(
                userId, UserAuditAction.PASSWORD_CHANGE, "修改密码成功", true));
        return true;
    }
}
