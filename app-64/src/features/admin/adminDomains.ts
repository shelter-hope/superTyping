/**
 * 后台三分域：平台管理 / 内容运营 / 数据分析。
 *
 * 前端只负责导航可见范围；服务端权威校验在 admin-svc `AdminDomainPolicy`
 * （路径 → 分区、数据域只读、角色分配仅超级管理员）。两处映射需保持同构。
 */
import type { UserRole } from '@/types/user';

export type AdminDomain = 'platform' | 'content' | 'data';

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
  keyConfusion: 'data',
  notifications: 'content',
  logs: 'platform',
  rules: 'content',
  lab: 'platform',
};

/** 角色可访问的后台分区；普通用户为空数组。 */
export function roleAdminDomains(role: UserRole | null | undefined): AdminDomain[] {
  switch (role) {
    case 'admin':
      return [...ADMIN_DOMAIN_ORDER];
    case 'platform_admin':
      return ['platform'];
    case 'content_admin':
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
  return canAccessAdminDomain(role, ADMIN_TAB_DOMAINS[tab]);
}
