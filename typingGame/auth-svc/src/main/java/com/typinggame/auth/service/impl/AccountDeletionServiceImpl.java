package com.typinggame.auth.service.impl;

import com.typinggame.auth.entity.AuthCredential;
import com.typinggame.auth.repository.AuthCredentialRepository;
import com.typinggame.auth.service.AccountDeletionService;
import com.typinggame.auth.support.client.AccountDeletionRemoteClient;
import com.typinggame.auth.support.client.UserAuditClient;
import com.typinggame.auth.support.client.UserProfileClient;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.common.security.TokenRevocationService;
import com.typinggame.dto.audit.UserAuditAction;
import com.typinggame.dto.audit.UserAuditEventDTO;
import com.typinggame.dto.auth.DeleteAccountDTO;
import com.typinggame.dto.user.UserProfileDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;

/**
 * 账号注销实现：先做密码与用户名双重确认，再清理各服务数据，最后删除凭证并吊销该用户全部令牌。
 *
 * <p>一致性取舍：数据清理失败时不删除凭证，账号仍可登录并重试；已删除的部分服务数据不会恢复，
 * 但各内部接口幂等，重试只会补齐剩余服务。只有全部远端成功后，才进入本地凭证删除阶段。</p>
 */
@Service
public class AccountDeletionServiceImpl implements AccountDeletionService {

    private static final Logger log = LoggerFactory.getLogger(AccountDeletionServiceImpl.class);

    private final AuthCredentialRepository credentialRepository;
    private final AccountLocalCleanupService localCleanupService;
    private final BCryptPasswordEncoder passwordEncoder;
    private final UserProfileClient userProfileClient;
    private final AccountDeletionRemoteClient remoteClient;
    private final TokenRevocationService tokenRevocationService;
    private final UserAuditClient userAuditClient;

    @Value("${jwt.refresh-expiration:604800000}")
    private long jwtRefreshExpiration;

    public AccountDeletionServiceImpl(AuthCredentialRepository credentialRepository,
                                      AccountLocalCleanupService localCleanupService,
                                      BCryptPasswordEncoder passwordEncoder,
                                      UserProfileClient userProfileClient,
                                      AccountDeletionRemoteClient remoteClient,
                                      TokenRevocationService tokenRevocationService,
                                      UserAuditClient userAuditClient) {
        this.credentialRepository = credentialRepository;
        this.localCleanupService = localCleanupService;
        this.passwordEncoder = passwordEncoder;
        this.userProfileClient = userProfileClient;
        this.remoteClient = remoteClient;
        this.tokenRevocationService = tokenRevocationService;
        this.userAuditClient = userAuditClient;
    }

    @Override
    public void deleteAccount(Integer userId, DeleteAccountDTO deleteAccountDTO) {
        AuthCredential credential = credentialRepository.findByUserId(userId)
                .orElseThrow(() -> BusinessException.notFound("用户不存在"));

        // 用户名以服务端档案为准，前端确认文本只用于比对，不能作为身份依据
        UserProfileDTO profile = userProfileClient.getById(userId);
        if (profile == null || profile.getUsername() == null) {
            throw BusinessException.notFound("用户不存在");
        }
        if (!profile.getUsername().equals(deleteAccountDTO.getConfirmText().trim())) {
            throw BusinessException.badRequest("确认用户名不一致");
        }
        if (!passwordEncoder.matches(deleteAccountDTO.getPassword(), credential.getPasswordHash())) {
            throw BusinessException.badRequest("密码错误");
        }

        List<String> failedServices = remoteClient.deleteRemoteData(userId);
        if (!failedServices.isEmpty()) {
            log.warn("账号注销未完成, userId={}, 失败服务={}", userId, failedServices);
            userAuditClient.record(new UserAuditEventDTO(userId, UserAuditAction.ACCOUNT_DELETE,
                    "远端清理失败: " + String.join("、", failedServices), false));
            throw new BusinessException(503, "以下数据清理失败，请稍后重试：" + String.join("、", failedServices));
        }

        localCleanupService.cleanup(userId, credential);
        // 兜底：无法枚举其他设备令牌，按用户维度吊销到刷新令牌最长有效期
        tokenRevocationService.revokeUser(userId, Duration.ofMillis(jwtRefreshExpiration));
        userAuditClient.record(new UserAuditEventDTO(userId, UserAuditAction.ACCOUNT_DELETE, "账号注销完成", true));
        log.info("账号注销完成, userId={}", userId);
    }
}
