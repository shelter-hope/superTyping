package com.typinggame.admin.service;

import com.typinggame.admin.entity.AdminOperationLog;
import com.typinggame.admin.repository.AdminOperationLogRepository;
import com.typinggame.common.admin.AdminFilter;
import com.typinggame.common.admin.AdminPageSupport;
import com.typinggame.dto.audit.UserAuditEventDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 后台操作审计：记录写操作的请求与结果。
 * 边界：审计失败只告警，不影响业务；落库前必须对密码、令牌等敏感字段打码。
 */
@Slf4j
@Service
public class OperationLogService {

    static final int MAX_BODY = 2000;

    /** 用户侧敏感操作在审计表中的固定方法标识，前端可按「敏感操作」筛选。 */
    static final String USER_AUDIT_METHOD = "AUDIT";

    static final String USER_AUDIT_PATH_PREFIX = "user:";

    /** JSON 敏感字段（password/token/secret/authorization 等），值统一替换为 ***。 */
    private static final Pattern SENSITIVE_JSON_FIELD = Pattern.compile(
            "(?i)(\"(?:password|passwd|oldPassword|newPassword|confirmPassword|token|accessToken|refreshToken|secret|authorization|credential)\"\\s*:\\s*\")(?:[^\"\\\\]|\\\\.)*(\")");

    /** 查询串中的敏感参数（?token=...&password=...）。 */
    private static final Pattern SENSITIVE_QUERY_PARAM = Pattern.compile(
            "(?i)((?:password|passwd|token|access_token|refresh_token|secret|authorization)=)[^&]*");

    private final AdminOperationLogRepository repository;

    public OperationLogService(AdminOperationLogRepository repository) {
        this.repository = repository;
    }

    /** 记录失败只打日志，不能影响后台操作本身 */
    public void record(Integer operatorId, String method, String path, String query, String body,
                       int status, String ip, long durationMs) {
        try {
            AdminOperationLog entry = new AdminOperationLog();
            entry.setOperatorId(operatorId);
            entry.setMethod(method);
            entry.setPath(truncate(path, 255));
            entry.setQueryString(truncate(redactQuery(query), 500));
            entry.setRequestBody(truncate(redactSensitive(body), MAX_BODY));
            entry.setResponseStatus(status);
            entry.setSuccess(status >= 200 && status < 300);
            entry.setIp(truncate(ip, 64));
            entry.setDurationMs((int) Math.min(Integer.MAX_VALUE, durationMs));
            entry.setCreateTime(LocalDateTime.now());
            repository.save(entry);
        } catch (RuntimeException e) {
            log.warn("记录后台操作日志失败: {} {}", method, path, e);
        }
    }

    /**
     * 记录用户侧敏感操作（改密/注销/导出）：复用后台审计表，method 固定 AUDIT、path 为 user:&lt;ACTION&gt;。
     * 失败只返回 false 并告警，审计不得影响用户主流程。
     */
    public boolean recordUserEvent(UserAuditEventDTO event) {
        if (event == null || event.getUserId() == null || event.getAction() == null) {
            return false;
        }
        try {
            boolean success = event.getSuccess() == null || event.getSuccess();
            AdminOperationLog entry = new AdminOperationLog();
            entry.setOperatorId(event.getUserId());
            entry.setMethod(USER_AUDIT_METHOD);
            entry.setPath(truncate(USER_AUDIT_PATH_PREFIX + event.getAction().name(), 255));
            entry.setRequestBody(truncate(redactSensitive(event.getDetail()), MAX_BODY));
            entry.setResponseStatus(success ? 200 : 500);
            entry.setSuccess(success);
            entry.setDurationMs(0);
            entry.setCreateTime(LocalDateTime.now());
            repository.save(entry);
            return true;
        } catch (RuntimeException e) {
            log.warn("记录用户审计事件失败: userId={} action={}", event.getUserId(), event.getAction(), e);
            return false;
        }
    }

    public Map<String, Object> list(int page, int pageSize, Integer operatorId, String method, String path, Boolean success) {
        AdminFilter<AdminOperationLog> f = AdminFilter.of(AdminOperationLog.class)
                .eq("operatorId", operatorId)
                .eq("method", method == null ? null : method.toUpperCase())
                .like("path", path)
                .eq("success", success);
        PageRequest pr = PageRequest.of(Math.max(0, page - 1), Math.min(200, Math.max(1, pageSize)), Sort.by(Sort.Direction.DESC, "id"));
        return AdminPageSupport.pageMap("items", repository.findAll(f, pr));
    }

    static String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }

    static String redactSensitive(String body) {
        if (body == null || body.isEmpty()) return body;
        return SENSITIVE_JSON_FIELD.matcher(body).replaceAll("$1***$2");
    }

    static String redactQuery(String query) {
        if (query == null || query.isEmpty()) return query;
        return SENSITIVE_QUERY_PARAM.matcher(query).replaceAll("$1***");
    }
}
