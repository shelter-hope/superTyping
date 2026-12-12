package com.typinggame.auth.service.impl;

import com.typinggame.auth.entity.AuthCredential;
import com.typinggame.auth.repository.ApiKeyRepository;
import com.typinggame.auth.repository.AuthCredentialRepository;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 本地清理：注销时删除该用户全部 API Key 与登录凭证。
 */
class AccountLocalCleanupServiceTest {

    @Test
    void cleanupDeletesApiKeysAndCredential() {
        AuthCredentialRepository credentialRepository = mock(AuthCredentialRepository.class);
        ApiKeyRepository apiKeyRepository = mock(ApiKeyRepository.class);
        AccountLocalCleanupService service = new AccountLocalCleanupService(credentialRepository, apiKeyRepository);
        AuthCredential credential = new AuthCredential();

        service.cleanup(7, credential);

        verify(apiKeyRepository).deleteByUserId(7);
        verify(credentialRepository).delete(credential);
    }
}
