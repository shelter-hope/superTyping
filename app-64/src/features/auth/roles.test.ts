/**
 * 角色模型测试：后台入口判定必须与后端角色白名单一致，避免前端放行越权入口。
 */
import { describe, expect, it } from 'vitest';

import { ADMIN_ROLES, USER_ROLE_LABELS, isAdminRole, isSuperAdminRole } from './roles';

describe('features/auth roles', () => {
  it('后台角色覆盖超级管理员、三域管理员、客服与内容审核', () => {
    expect(ADMIN_ROLES).toEqual([
      'admin',
      'platform_admin',
      'content_admin',
      'data_admin',
      'support',
      'content_reviewer',
    ]);
    expect(USER_ROLE_LABELS.platform_admin).toBe('平台管理员');
    expect(USER_ROLE_LABELS.content_reviewer).toBe('内容审核');
  });

  it('区分任意后台管理员与超级管理员', () => {
    expect(isAdminRole('support')).toBe(true);
    expect(isAdminRole('user')).toBe(false);
    expect(isAdminRole(null)).toBe(false);
    expect(isAdminRole(undefined)).toBe(false);
    expect(isSuperAdminRole('admin')).toBe(true);
    expect(isSuperAdminRole('platform_admin')).toBe(false);
  });
});
