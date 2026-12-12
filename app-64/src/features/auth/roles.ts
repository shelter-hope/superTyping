/**
 * 账号角色模型：与后端 `libs/security` 的角色白名单保持一致。
 * 后台三分域（平台/内容/数据）的可见范围由 `features/admin/adminDomains.ts` 定义。
 */
import type { UserRole } from '@/types/user';

/** 后台角色集合：超级管理员 + 三域管理员 + 客服 + 内容审核。 */
export const ADMIN_ROLES: UserRole[] = [
  'admin',
  'platform_admin',
  'content_admin',
  'data_admin',
  'support',
  'content_reviewer',
];

export const USER_ROLE_LABELS: Record<UserRole, string> = {
  user: '普通用户',
  admin: '超级管理员',
  platform_admin: '平台管理员',
  content_admin: '内容运营',
  data_admin: '数据分析',
  support: '客服',
  content_reviewer: '内容审核',
};

/** 是否后台管理员（任意一域即可进入管理台）。 */
export function isAdminRole(role: UserRole | null | undefined): boolean {
  return role != null && ADMIN_ROLES.includes(role);
}

/** 超级管理员：唯一可访问全部后台分区并分配角色的角色。 */
export function isSuperAdminRole(role: UserRole | null | undefined): boolean {
  return role === 'admin';
}
