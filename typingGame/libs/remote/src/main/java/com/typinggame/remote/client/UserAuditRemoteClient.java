package com.typinggame.remote.client;

import com.typinggame.dto.audit.UserAuditEventDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestTemplate;

/**
 * 用户侧敏感操作审计客户端：调用 admin-svc {@code POST /api/v1/internal/audit/events} 统一留痕。
 *
 * <p>fail-soft：审计是旁路能力，上报失败只告警并返回 false，不得阻断改密、注销、导出主流程。</p>
 */
public class UserAuditRemoteClient {

    private static final Logger log = LoggerFactory.getLogger(UserAuditRemoteClient.class);

    private static final String AUDIT_PATH = "/api/v1/internal/audit/events";

    private final RestTemplate restTemplate;

    private final String auditUrl;

    public UserAuditRemoteClient(RestTemplate restTemplate, String adminSvcBaseUrl) {
        this.restTemplate = restTemplate;
        this.auditUrl = normalizeBaseUrl(adminSvcBaseUrl) + AUDIT_PATH;
    }

    /** 上报一次敏感操作；返回是否成功送达，调用方无需处理失败。 */
    public boolean record(UserAuditEventDTO event) {
        try {
            restTemplate.postForEntity(auditUrl, event, Void.class);
            return true;
        } catch (RuntimeException e) {
            log.warn("用户审计上报失败, userId={}, action={}, reason={}",
                    event == null ? null : event.getUserId(),
                    event == null ? null : event.getAction(),
                    e.getMessage());
            return false;
        }
    }

    private static String normalizeBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return "";
        }
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }
}
