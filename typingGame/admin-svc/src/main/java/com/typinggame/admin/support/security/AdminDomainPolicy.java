package com.typinggame.admin.support.security;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 后台接口路径 → 三分域映射与角色准入策略。
 *
 * <p>设计意图：后台入口只有一个（admin-svc 代理），把「谁能访问哪个分区」集中在一个纯函数里，
 * 既避免在 17 个前端组件与多个 Controller 里散落判断，也便于单元测试覆盖。
 *
 * <p>准入规则：
 * <ol>
 *     <li>超级管理员（角色 admin）可访问全部；</li>
 *     <li>三域管理员只能访问自己的分区；数据域默认只读（写操作仅超级管理员）；</li>
 *     <li>角色分配（PATCH /users/{id}/role）只允许超级管理员，防止平台管理员自我提权；</li>
 *     <li>未列入映射的新接口按平台域处理（fail-closed，避免默认向低权限角色开放）。</li>
 * </ol>
 *
 * <p>线程安全：无状态静态策略，可并发调用。
 */
public final class AdminDomainPolicy {

    public static final String ROLE_ADMIN = "ROLE_ADMIN";
    public static final String ROLE_PLATFORM_ADMIN = "ROLE_PLATFORM_ADMIN";
    public static final String ROLE_CONTENT_ADMIN = "ROLE_CONTENT_ADMIN";
    public static final String ROLE_DATA_ADMIN = "ROLE_DATA_ADMIN";

    private static final Pattern ROLE_ASSIGNMENT_PATH = Pattern.compile("^/users/[^/]+/role$");

    /** 有序前缀表：更具体的前缀必须排在更宽泛的前缀之前。 */
    private static final List<PathRule> RULES = List.of(
            // 数据分析域
            new PathRule("/overview", AdminDomain.DATA),
            new PathRule("/game-records", AdminDomain.DATA),
            new PathRule("/leaderboard-entries", AdminDomain.DATA),
            new PathRule("/character-stats", AdminDomain.DATA),
            new PathRule("/key-confusion", AdminDomain.DATA),
            new PathRule("/user-model-adapt-logs", AdminDomain.DATA),
            new PathRule("/string-parents", AdminDomain.DATA),
            new PathRule("/user-conversations", AdminDomain.DATA),
            new PathRule("/friend-chat-messages", AdminDomain.DATA),
            new PathRule("/ai-conversations", AdminDomain.DATA),
            new PathRule("/ai-chat-messages", AdminDomain.DATA),
            new PathRule("/user-game-mode-configs", AdminDomain.DATA),
            new PathRule("/user-monster-configs", AdminDomain.DATA),
            new PathRule("/user-model-params", AdminDomain.DATA),
            new PathRule("/user-daily-stats", AdminDomain.DATA),
            new PathRule("/user-info-snapshots", AdminDomain.DATA),
            // 内容运营域
            new PathRule("/system-dictionaries", AdminDomain.CONTENT),
            new PathRule("/system-dictionary-words", AdminDomain.CONTENT),
            new PathRule("/custom-dictionaries", AdminDomain.CONTENT),
            new PathRule("/custom-dictionary-words", AdminDomain.CONTENT),
            new PathRule("/system-notifications", AdminDomain.CONTENT),
            new PathRule("/game-rules", AdminDomain.CONTENT),
            new PathRule("/monster-configs", AdminDomain.CONTENT),
            new PathRule("/system-monster-type-configs", AdminDomain.CONTENT),
            new PathRule("/system-monster-common-configs", AdminDomain.CONTENT),
            new PathRule("/monster-data", AdminDomain.CONTENT),
            // 平台管理域
            new PathRule("/users", AdminDomain.PLATFORM),
            new PathRule("/friend-relations", AdminDomain.PLATFORM),
            new PathRule("/user-app-configs", AdminDomain.PLATFORM),
            new PathRule("/system-params", AdminDomain.PLATFORM),
            new PathRule("/config-templates", AdminDomain.PLATFORM),
            new PathRule("/character-rules", AdminDomain.PLATFORM),
            new PathRule("/movement-rules", AdminDomain.PLATFORM),
            new PathRule("/difficulty-params", AdminDomain.PLATFORM),
            new PathRule("/model-constants", AdminDomain.PLATFORM),
            new PathRule("/model-init-params", AdminDomain.PLATFORM),
            new PathRule("/operation-logs", AdminDomain.PLATFORM),
            // 开放读 API Key 属于平台凭证：平台管理员可查看，签发/吊销仅超级管理员（见 requiresSuperAdmin）
            new PathRule("/api-keys", AdminDomain.PLATFORM),
            new PathRule("/lab", AdminDomain.PLATFORM)
    );

    /** 写操作仅超级管理员可执行的路径前缀（长期凭证签发/吊销等同于发放入口凭证）。 */
    private static final List<String> SUPER_ADMIN_WRITE_PREFIXES = List.of("/api-keys");

    private AdminDomainPolicy() {
    }

    /** 后台子路径（以 `/` 开头的相对路径）归属的分区；未知路径按平台域（fail-closed）。 */
    public static AdminDomain domainOf(String adminPath) {
        for (PathRule rule : RULES) {
            if (rule.matches(adminPath)) {
                return rule.domain();
            }
        }
        return AdminDomain.PLATFORM;
    }

    /** 是否允许该请求访问；authorities 来自 JWT（ROLE_ 前缀）。 */
    public static boolean isAllowed(String adminPath, String httpMethod, Set<String> authorities) {
        if (isSuperAdmin(authorities)) {
            return true;
        }
        if (requiresSuperAdmin(adminPath, httpMethod)) {
            return false;
        }
        AdminDomain domain = domainOf(adminPath);
        if (domain == AdminDomain.DATA && !isReadMethod(httpMethod)) {
            return false;
        }
        return authorities.contains(authorityOf(domain));
    }

    /**
     * 超级管理员判定：持有 ROLE_ADMIN 且没有任何 `*_ADMIN` 精确角色。
     * 三域管理员的令牌同样带 ROLE_ADMIN（兼容下游 internal 接口），因此必须先排除精确角色。
     */
    public static boolean isSuperAdmin(Set<String> authorities) {
        return authorities.contains(ROLE_ADMIN) && !hasDomainRole(authorities);
    }

    public static boolean hasDomainRole(Set<String> authorities) {
        return authorities.contains(ROLE_PLATFORM_ADMIN)
                || authorities.contains(ROLE_CONTENT_ADMIN)
                || authorities.contains(ROLE_DATA_ADMIN);
    }

    private static String authorityOf(AdminDomain domain) {
        return switch (domain) {
            case PLATFORM -> ROLE_PLATFORM_ADMIN;
            case CONTENT -> ROLE_CONTENT_ADMIN;
            case DATA -> ROLE_DATA_ADMIN;
        };
    }

    /**
     * 仅超级管理员可执行的写操作：
     * 角色分配是提权入口；API Key 签发/吊销等同于发放入口凭证，避免低权限管理员绕过审计长期访问开放接口。
     */
    public static boolean requiresSuperAdmin(String adminPath, String httpMethod) {
        if (isReadMethod(httpMethod) || adminPath == null) {
            return false;
        }
        if (ROLE_ASSIGNMENT_PATH.matcher(adminPath).matches()) {
            return true;
        }
        return SUPER_ADMIN_WRITE_PREFIXES.stream().anyMatch(adminPath::startsWith);
    }

    public static boolean isReadMethod(String httpMethod) {
        return "GET".equalsIgnoreCase(httpMethod)
                || "HEAD".equalsIgnoreCase(httpMethod)
                || "OPTIONS".equalsIgnoreCase(httpMethod);
    }

    private record PathRule(String prefix, AdminDomain domain) {
        boolean matches(String path) {
            return path != null && path.startsWith(prefix);
        }
    }
}
