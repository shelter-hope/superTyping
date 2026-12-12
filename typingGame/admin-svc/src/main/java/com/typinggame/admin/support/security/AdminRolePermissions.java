package com.typinggame.admin.support.security;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * 角色 → 权限点映射。角色体系固定为「超级管理员 + 三域管理员 + 客服 + 内容审核」，后续岗位扩展只需在此登记。
 *
 * <p>边界：三域管理员仍保持原有写权限；客服只读用户资料；内容审核只读内容资源；
 * API Key 签发/吊销与角色分配不通过权限授予，继续由 {@link AdminDomainPolicy#requiresSuperAdmin} 强制超级管理员。
 *
 * <p>线程安全：映射在类初始化时冻结，只读枚举集合，可并发调用。
 */
public final class AdminRolePermissions {

    private static final Set<AdminPermission> READ_ONLY = Set.of();

    private static final Map<String, Set<AdminPermission>> BY_AUTHORITY = Map.of(
            AdminDomainPolicy.ROLE_PLATFORM_ADMIN, Set.of(
                    AdminPermission.PLATFORM_USERS_READ,
                    AdminPermission.PLATFORM_USERS_WRITE,
                    AdminPermission.PLATFORM_CONFIG_READ,
                    AdminPermission.PLATFORM_CONFIG_WRITE,
                    AdminPermission.PLATFORM_LOGS_READ,
                    AdminPermission.PLATFORM_APIKEY_READ,
                    AdminPermission.PLATFORM_LAB_READ,
                    AdminPermission.PLATFORM_LAB_WRITE),
            AdminDomainPolicy.ROLE_CONTENT_ADMIN, Set.of(
                    AdminPermission.CONTENT_DICT_READ,
                    AdminPermission.CONTENT_DICT_WRITE,
                    AdminPermission.CONTENT_NOTICE_READ,
                    AdminPermission.CONTENT_NOTICE_WRITE,
                    AdminPermission.CONTENT_RULE_READ,
                    AdminPermission.CONTENT_RULE_WRITE,
                    AdminPermission.CONTENT_MONSTER_READ,
                    AdminPermission.CONTENT_MONSTER_WRITE),
            AdminDomainPolicy.ROLE_DATA_ADMIN, Set.of(
                    AdminPermission.DATA_READ),
            AdminDomainPolicy.ROLE_SUPPORT, Set.of(
                    AdminPermission.PLATFORM_USERS_READ),
            AdminDomainPolicy.ROLE_CONTENT_REVIEWER, Set.of(
                    AdminPermission.CONTENT_DICT_READ,
                    AdminPermission.CONTENT_NOTICE_READ,
                    AdminPermission.CONTENT_RULE_READ,
                    AdminPermission.CONTENT_MONSTER_READ));

    private AdminRolePermissions() {
    }

    /** 汇总 authorities 中所有精确角色对应的权限点；超级管理员由调用方短路为全量权限。 */
    public static Set<AdminPermission> of(Set<String> authorities) {
        if (authorities == null || authorities.isEmpty()) {
            return READ_ONLY;
        }
        EnumSet<AdminPermission> permissions = EnumSet.noneOf(AdminPermission.class);
        for (String authority : authorities) {
            Set<AdminPermission> granted = BY_AUTHORITY.get(authority);
            if (granted != null) {
                permissions.addAll(granted);
            }
        }
        return permissions;
    }
}
