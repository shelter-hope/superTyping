/**
 * 后台权限模型：角色 → 权限点 → 页签/操作。
 *
 * 前端只负责导航可见范围与只读态展示；服务端权威校验在 admin-svc
 * `AdminDomainPolicy`（路径 → 权限点）与 `AdminRolePermissions`（角色 → 权限点）。
 * 两处角色映射需保持同构：新增角色或权限点时同时更新后端枚举与本文件。
 */
import type { UserRole } from '@/types/user';

export type AdminDomain = 'platform' | 'content' | 'data';

/** 后台权限点：与后端 AdminPermission 一一对应。 */
export type AdminPermission =
  | 'platform.users.read'
  | 'platform.users.write'
  | 'platform.config.read'
  | 'platform.config.write'
  | 'platform.logs.read'
  | 'platform.apikey.read'
  | 'platform.apikey.write'
  | 'platform.lab.read'
  | 'platform.lab.write'
  | 'content.dict.read'
  | 'content.dict.write'
  | 'content.notice.read'
  | 'content.notice.write'
  | 'content.rule.read'
  | 'content.rule.write'
  | 'content.monster.read'
  | 'content.monster.write'
  | 'data.read';

/** 导航分组顺序。 */
export const ADMIN_DOMAIN_ORDER: AdminDomain[] = ['platform', 'content', 'data'];

export const ADMIN_DOMAIN_LABELS: Record<AdminDomain, string> = {
  platform: '平台管理',
  content: '内容运营',
  data: '数据分析',
};

export type AdminTabId =
  | 'dashboard'
  | 'users'
  | 'records'
  | 'monsters'
  | 'trend'
  | 'systemParams'
  | 'apiKeys'
  | 'systemDicts'
  | 'leaderboard'
  | 'charStats'
  | 'aiUsage'
  | 'keyConfusion'
  | 'notifications'
  | 'advanced'
  | 'logs'
  | 'rules'
  | 'lab';

/** 每个后台页签归属的分区。 */
export const ADMIN_TAB_DOMAINS: Record<AdminTabId, AdminDomain> = {
  dashboard: 'data',
  users: 'platform',
  records: 'data',
  monsters: 'content',
  trend: 'data',
  systemParams: 'platform',
  apiKeys: 'platform',
  advanced: 'platform',
  systemDicts: 'content',
  leaderboard: 'data',
  charStats: 'data',
  aiUsage: 'data',
  keyConfusion: 'data',
  notifications: 'content',
  logs: 'platform',
  rules: 'content',
  lab: 'platform',
};

/** 页签可见所需的最小权限点（读权限）。 */
export const ADMIN_TAB_PERMISSIONS: Record<AdminTabId, AdminPermission> = {
  dashboard: 'data.read',
  users: 'platform.users.read',
  records: 'data.read',
  monsters: 'content.monster.read',
  trend: 'data.read',
  systemParams: 'platform.config.read',
  apiKeys: 'platform.apikey.read',
  advanced: 'platform.config.read',
  systemDicts: 'content.dict.read',
  leaderboard: 'data.read',
  charStats: 'data.read',
  aiUsage: 'data.read',
  keyConfusion: 'data.read',
  notifications: 'content.notice.read',
  logs: 'platform.logs.read',
  rules: 'content.rule.read',
  lab: 'platform.lab.read',
};

const ALL_ADMIN_PERMISSIONS: AdminPermission[] = Object.values(ADMIN_TAB_PERMISSIONS).concat([
  'platform.users.write',
  'platform.config.write',
  'platform.apikey.write',
  'platform.lab.write',
  'content.dict.write',
  'content.notice.write',
  'content.rule.write',
  'content.monster.write',
]);

/** 角色 → 权限点：与后端 AdminRolePermissions 保持一致。 */
export const ADMIN_ROLE_PERMISSIONS: Record<UserRole, AdminPermission[]> = {
  user: [],
  admin: ALL_ADMIN_PERMISSIONS,
  platform_admin: [
    'platform.users.read',
    'platform.users.write',
    'platform.config.read',
    'platform.config.write',
    'platform.logs.read',
    'platform.apikey.read',
    'platform.lab.read',
    'platform.lab.write',
  ],
  content_admin: [
    'content.dict.read',
    'content.dict.write',
    'content.notice.read',
    'content.notice.write',
    'content.rule.read',
    'content.rule.write',
    'content.monster.read',
    'content.monster.write',
  ],
  data_admin: ['data.read'],
  support: ['platform.users.read'],
  content_reviewer: [
    'content.dict.read',
    'content.notice.read',
    'content.rule.read',
    'content.monster.read',
  ],
};

export function adminPermissionsFor(role: UserRole | null | undefined): Set<AdminPermission> {
  return new Set(role ? ADMIN_ROLE_PERMISSIONS[role] : []);
}

export function hasAdminPermission(
  role: UserRole | null | undefined,
  permission: AdminPermission,
): boolean {
  return adminPermissionsFor(role).has(permission);
}

/** 角色可访问的后台分区；普通用户为空数组。 */
export function roleAdminDomains(role: UserRole | null | undefined): AdminDomain[] {
  switch (role) {
    case 'admin':
      return [...ADMIN_DOMAIN_ORDER];
    case 'platform_admin':
    case 'support':
      return ['platform'];
    case 'content_admin':
    case 'content_reviewer':
      return ['content'];
    case 'data_admin':
      return ['data'];
    default:
      return [];
  }
}

export function canAccessAdminDomain(
  role: UserRole | null | undefined,
  domain: AdminDomain,
): boolean {
  return roleAdminDomains(role).includes(domain);
}

export function canAccessAdminTab(
  role: UserRole | null | undefined,
  tab: AdminTabId,
): boolean {
  return hasAdminPermission(role, ADMIN_TAB_PERMISSIONS[tab]);
}
