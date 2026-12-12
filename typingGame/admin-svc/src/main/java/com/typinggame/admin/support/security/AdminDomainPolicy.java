package com.typinggame.admin.support.security;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 后台接口路径 → 分区 / 权限点的映射与角色准入策略。
 *
 * <p>设计意图：后台入口只有一个（admin-svc 代理），把「谁能访问哪个分区、需要哪个权限点」集中在一个纯函数里，
 * 既避免在 17 个前端组件与多个 Controller 里散落判断，也便于单元测试覆盖。
 *
 * <p>准入规则：
 * <ol>
 *     <li>超级管理员（角色 admin）可访问全部；</li>
 *     <li>其他角色按 {@link AdminRolePermissions} 获得的权限点判定，读方法取 READ、写方法取 WRITE；</li>
 *     <li>数据域只读；未登记的路径按平台配置读写权限兜底（fail-closed，不会向低权限角色开放）；</li>
 *     <li>角色分配（PATCH /users/{id}/role）与开放 API Key 写操作只允许超级管理员。</li>
 * </ol>
 *
 * <p>线程安全：无状态静态策略，可并发调用。
 */
public final class AdminDomainPolicy {

    public static final String ROLE_ADMIN = "ROLE_ADMIN";
    public static final String ROLE_PLATFORM_ADMIN = "ROLE_PLATFORM_ADMIN";
    public static final String ROLE_CONTENT_ADMIN = "ROLE_CONTENT_ADMIN";
    public static final String ROLE_DATA_ADMIN = "ROLE_DATA_ADMIN";
    public static final String ROLE_SUPPORT = "ROLE_SUPPORT";
    public static final String ROLE_CONTENT_REVIEWER = "ROLE_CONTENT_REVIEWER";

    private static final Pattern ROLE_ASSIGNMENT_PATH = Pattern.compile("^/users/[^/]+/role$");

    /** 有序前缀表：更具体的前缀必须排在更宽泛的前缀之前。 */
    private static final List<PathRule> RULES = List.of(
            // 数据分析域（只读）
            new PathRule("/overview", AdminDomain.DATA, AdminPermission.DATA_READ, null),
            new PathRule("/game-records", AdminDomain.DATA, AdminPermission.DATA_READ, null),
            new PathRule("/leaderboard-entries", AdminDomain.DATA, AdminPermission.DATA_READ, null),
            new PathRule("/character-stats", AdminDomain.DATA, AdminPermission.DATA_READ, null),
            new PathRule("/key-confusion", AdminDomain.DATA, AdminPermission.DATA_READ, null),
            new PathRule("/user-model-adapt-logs", AdminDomain.DATA, AdminPermission.DATA_READ, null),
            new PathRule("/string-parents", AdminDomain.DATA, AdminPermission.DATA_READ, null),
            new PathRule("/user-conversations", AdminDomain.DATA, AdminPermission.DATA_READ, null),
            new PathRule("/friend-chat-messages", AdminDomain.DATA, AdminPermission.DATA_READ, null),
            new PathRule("/ai-conversations", AdminDomain.DATA, AdminPermission.DATA_READ, null),
            new PathRule("/ai-chat-messages", AdminDomain.DATA, AdminPermission.DATA_READ, null),
            new PathRule("/ai-usage", AdminDomain.DATA, AdminPermission.DATA_READ, null),
            new PathRule("/user-game-mode-configs", AdminDomain.DATA, AdminPermission.DATA_READ, null),
            new PathRule("/user-monster-configs", AdminDomain.DATA, AdminPermission.DATA_READ, null),
            new PathRule("/user-model-params", AdminDomain.DATA, AdminPermission.DATA_READ, null),
            new PathRule("/user-daily-stats", AdminDomain.DATA, AdminPermission.DATA_READ, null),
            new PathRule("/user-info-snapshots", AdminDomain.DATA, AdminPermission.DATA_READ, null),
            // 内容运营域
            new PathRule("/system-dictionaries", AdminDomain.CONTENT,
                    AdminPermission.CONTENT_DICT_READ, AdminPermission.CONTENT_DICT_WRITE),
            new PathRule("/system-dictionary-words", AdminDomain.CONTENT,
                    AdminPermission.CONTENT_DICT_READ, AdminPermission.CONTENT_DICT_WRITE),
            new PathRule("/custom-dictionaries", AdminDomain.CONTENT,
                    AdminPermission.CONTENT_DICT_READ, AdminPermission.CONTENT_DICT_WRITE),
            new PathRule("/custom-dictionary-words", AdminDomain.CONTENT,
                    AdminPermission.CONTENT_DICT_READ, AdminPermission.CONTENT_DICT_WRITE),
            new PathRule("/system-notifications", AdminDomain.CONTENT,
                    AdminPermission.CONTENT_NOTICE_READ, AdminPermission.CONTENT_NOTICE_WRITE),
            new PathRule("/game-rules", AdminDomain.CONTENT,
                    AdminPermission.CONTENT_RULE_READ, AdminPermission.CONTENT_RULE_WRITE),
            new PathRule("/monster-configs", AdminDomain.CONTENT,
                    AdminPermission.CONTENT_MONSTER_READ, AdminPermission.CONTENT_MONSTER_WRITE),
            new PathRule("/system-monster-type-configs", AdminDomain.CONTENT,
                    AdminPermission.CONTENT_MONSTER_READ, AdminPermission.CONTENT_MONSTER_WRITE),
            new PathRule("/system-monster-common-configs", AdminDomain.CONTENT,
                    AdminPermission.CONTENT_MONSTER_READ, AdminPermission.CONTENT_MONSTER_WRITE),
            new PathRule("/monster-data", AdminDomain.CONTENT,
                    AdminPermission.CONTENT_MONSTER_READ, AdminPermission.CONTENT_MONSTER_WRITE),
            // 平台管理域
            new PathRule("/users", AdminDomain.PLATFORM,
                    AdminPermission.PLATFORM_USERS_READ, AdminPermission.PLATFORM_USERS_WRITE),
            new PathRule("/friend-relations", AdminDomain.PLATFORM,
                    AdminPermission.PLATFORM_USERS_READ, AdminPermission.PLATFORM_USERS_WRITE),
            new PathRule("/user-app-configs", AdminDomain.PLATFORM,
                    AdminPermission.PLATFORM_CONFIG_READ, AdminPermission.PLATFORM_CONFIG_WRITE),
            new PathRule("/system-params", AdminDomain.PLATFORM,
                    AdminPermission.PLATFORM_CONFIG_READ, AdminPermission.PLATFORM_CONFIG_WRITE),
            new PathRule("/character-rules", AdminDomain.PLATFORM,
                    AdminPermission.PLATFORM_CONFIG_READ, AdminPermission.PLATFORM_CONFIG_WRITE),
            new PathRule("/movement-rules", AdminDomain.PLATFORM,
                    AdminPermission.PLATFORM_CONFIG_READ, AdminPermission.PLATFORM_CONFIG_WRITE),
            new PathRule("/difficulty-params", AdminDomain.PLATFORM,
                    AdminPermission.PLATFORM_CONFIG_READ, AdminPermission.PLATFORM_CONFIG_WRITE),
            new PathRule("/model-constants", AdminDomain.PLATFORM,
                    AdminPermission.PLATFORM_CONFIG_READ, AdminPermission.PLATFORM_CONFIG_WRITE),
            new PathRule("/model-init-params", AdminDomain.PLATFORM,
                    AdminPermission.PLATFORM_CONFIG_READ, AdminPermission.PLATFORM_CONFIG_WRITE),
            new PathRule("/operation-logs", AdminDomain.PLATFORM,
                    AdminPermission.PLATFORM_LOGS_READ, null),
            // 开放读 API Key 属于平台凭证：平台管理员可查看，签发/吊销仅超级管理员（见 requiresSuperAdmin）
            new PathRule("/api-keys", AdminDomain.PLATFORM,
                    AdminPermission.PLATFORM_APIKEY_READ, AdminPermission.PLATFORM_APIKEY_WRITE),
            new PathRule("/lab", AdminDomain.PLATFORM,
                    AdminPermission.PLATFORM_LAB_READ, AdminPermission.PLATFORM_LAB_WRITE)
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
        AdminPermission required = requiredPermission(adminPath, httpMethod);
        if (required == null) {
            return false;
        }
        return AdminRolePermissions.of(authorities).contains(required);
    }

    /**
     * 请求需要的权限点：读方法取 READ、写方法取 WRITE；数据域或未登记写操作的路径返回 null（拒绝）。
     * 未登记路径按平台配置权限兜底，保持历史默认域行为。
     */
    public static AdminPermission requiredPermission(String adminPath, String httpMethod) {
        boolean read = isReadMethod(httpMethod);
        for (PathRule rule : RULES) {
            if (rule.matches(adminPath)) {
                return read ? rule.readPermission() : rule.writePermission();
            }
        }
        return read ? AdminPermission.PLATFORM_CONFIG_READ : AdminPermission.PLATFORM_CONFIG_WRITE;
    }

    /**
     * 超级管理员判定：持有 ROLE_ADMIN 且没有任何精确后台角色。
     * 所有后台角色令牌同样带 ROLE_ADMIN（兼容下游 internal 接口），因此必须先排除精确角色。
     */
    public static boolean isSuperAdmin(Set<String> authorities) {
        return authorities.contains(ROLE_ADMIN) && !hasScopedRole(authorities);
    }

    /** 是否持有任一精确后台角色（含客服、内容审核）；用于避免把受限角色误判为超级管理员。 */
    public static boolean hasScopedRole(Set<String> authorities) {
        return authorities.contains(ROLE_PLATFORM_ADMIN)
                || authorities.contains(ROLE_CONTENT_ADMIN)
                || authorities.contains(ROLE_DATA_ADMIN)
                || authorities.contains(ROLE_SUPPORT)
                || authorities.contains(ROLE_CONTENT_REVIEWER);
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

    private record PathRule(String prefix,
                            AdminDomain domain,
                            AdminPermission readPermission,
                            AdminPermission writePermission) {
        boolean matches(String path) {
            return path != null && path.startsWith(prefix);
        }
    }
}
