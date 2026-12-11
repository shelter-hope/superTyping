package com.typinggame.auth.service.impl;

import com.typinggame.auth.entity.AuthCredential;
import com.typinggame.auth.repository.ApiKeyRepository;
import com.typinggame.auth.repository.AuthCredentialRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 账号注销的本地清理阶段：仅在本服务数据库内删除 API Key 与登录凭证。
 * 独立成 Bean 是为了把远程清理排除在事务之外，避免长事务占用认证库连接。
 */
@Service
public class AccountLocalCleanupService {

    private final AuthCredentialRepository credentialRepository;
    private final ApiKeyRepository apiKeyRepository;

    public AccountLocalCleanupService(AuthCredentialRepository credentialRepository,
                                      ApiKeyRepository apiKeyRepository) {
        this.credentialRepository = credentialRepository;
        this.apiKeyRepository = apiKeyRepository;
    }

    /** 删除凭证与 API Key；调用方必须确保所有远端数据已清理成功。 */
    @Transactional
    public void cleanup(Integer userId, AuthCredential credential) {
        apiKeyRepository.deleteByUserId(userId);
        credentialRepository.delete(credential);
    }
}
