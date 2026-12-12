package com.typinggame.game.support.client;

import com.typinggame.remote.client.UserAuditRemoteClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * game-core-svc 审计装配：导出等用户敏感操作上报 admin-svc 统一审计。
 * 失败语义由 {@link UserAuditRemoteClient} 统一 fail-soft，不影响导出响应。
 */
@Component
public class UserAuditClient extends UserAuditRemoteClient {

    public UserAuditClient(@Qualifier("gameRestTemplate") RestTemplate restTemplate,
                           @Value("${typinggame.remote.admin-svc-base-url:http://admin-svc:8085/admin-svc}") String adminSvcBaseUrl) {
        super(restTemplate, adminSvcBaseUrl);
    }
}
