package com.typinggame.admin.support.security;

/**
 * 后台权限点目录：按「资源 + 读/写」拆分，角色只通过 {@link AdminRolePermissions} 获得权限集合。
 *
 * <p>设计意图：角色数量会随运营岗位增加，但接口授权判断应稳定收敛在权限点上；
 * 新增后台接口时先在 {@link AdminDomainPolicy} 的路径表登记读/写权限点，未登记路径按平台配置权限兜底，
 * 避免新增端点被隐式放行。
 */
public enum AdminPermission {
    PLATFORM_USERS_READ,
    PLATFORM_USERS_WRITE,
    PLATFORM_CONFIG_READ,
    PLATFORM_CONFIG_WRITE,
    PLATFORM_LOGS_READ,
    PLATFORM_APIKEY_READ,
    PLATFORM_APIKEY_WRITE,
    PLATFORM_LAB_READ,
    PLATFORM_LAB_WRITE,
    CONTENT_DICT_READ,
    CONTENT_DICT_WRITE,
    CONTENT_NOTICE_READ,
    CONTENT_NOTICE_WRITE,
    CONTENT_RULE_READ,
    CONTENT_RULE_WRITE,
    CONTENT_MONSTER_READ,
    CONTENT_MONSTER_WRITE,
    DATA_READ
}
