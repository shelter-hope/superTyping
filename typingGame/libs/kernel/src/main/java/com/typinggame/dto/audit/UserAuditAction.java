package com.typinggame.dto.audit;

/**
 * 用户侧敏感操作类型：上报到 admin-svc 统一审计表，路径记为 {@code user:<ACTION>}。
 * 新增类型必须同步后台操作日志的「敏感操作」筛选说明。
 */
public enum UserAuditAction {
    PASSWORD_CHANGE,
    ACCOUNT_DELETE,
    DATA_EXPORT,
    MFA_ENABLE,
    MFA_DISABLE
}
