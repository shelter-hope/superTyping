package com.typinggame.auth.support.client;

import com.typinggame.remote.client.UserAuditRemoteClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * auth-svc 审计装配：复用带显式超时的出站客户端，向 admin-svc 上报用户敏感操作。
 * 失败语义由 {@link UserAuditRemoteClient} 统一 fail-soft，不阻断认证主流程。
 */
@Component
public class UserAuditClient extends UserAuditRemoteClient {

    public UserAuditClient(@Qualifier("authRestTemplate") RestTemplate restTemplate,
                           @Value("${auth.client.admin-svc-base-url:http://admin-svc:8085/admin-svc}") String adminSvcBaseUrl) {
        super(restTemplate, adminSvcBaseUrl);
    }
}
