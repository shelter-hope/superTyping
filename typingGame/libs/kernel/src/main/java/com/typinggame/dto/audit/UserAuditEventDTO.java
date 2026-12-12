package com.typinggame.dto.audit;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 用户侧敏感操作审计事件：auth-svc / game-core-svc 以 fail-soft 方式上报到 admin-svc。
 * detail 只允许放结果与上下文（如导出格式、失败服务名），不得包含密码、令牌或导出内容。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserAuditEventDTO {

    private Integer userId;

    private UserAuditAction action;

    private String detail;

    private Boolean success;
}
