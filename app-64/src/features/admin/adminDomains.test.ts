import { describe, expect, it } from 'vitest';
import {
  ADMIN_DOMAIN_ORDER,
  ADMIN_TAB_DOMAINS,
  canAccessAdminDomain,
  canAccessAdminTab,
  hasAdminPermission,
  roleAdminDomains,
  type AdminTabId,
} from './adminDomains';

const ALL_TABS = Object.keys(ADMIN_TAB_DOMAINS) as AdminTabId[];

describe('adminDomains', () => {
  it('超级管理员可见三个分区与全部页签', () => {
    expect(roleAdminDomains('admin')).toEqual(ADMIN_DOMAIN_ORDER);
    expect(ALL_TABS.every((tab) => canAccessAdminTab('admin', tab))).toBe(true);
  });

  it('三域管理员只看得到自己的分区', () => {
    expect(roleAdminDomains('platform_admin')).toEqual(['platform']);
    expect(roleAdminDomains('content_admin')).toEqual(['content']);
    expect(roleAdminDomains('data_admin')).toEqual(['data']);
  });

  it('平台管理员看不到内容与数据页签', () => {
    expect(canAccessAdminTab('platform_admin', 'users')).toBe(true);
    expect(canAccessAdminTab('platform_admin', 'systemParams')).toBe(true);
    expect(canAccessAdminTab('platform_admin', 'apiKeys')).toBe(true);
    expect(canAccessAdminTab('platform_admin', 'logs')).toBe(true);
    expect(canAccessAdminTab('platform_admin', 'rules')).toBe(false);
    expect(canAccessAdminTab('platform_admin', 'dashboard')).toBe(false);
    expect(canAccessAdminDomain('platform_admin', 'data')).toBe(false);
  });

  it('内容运营看不到平台与数据页签', () => {
    expect(canAccessAdminTab('content_admin', 'rules')).toBe(true);
    expect(canAccessAdminTab('content_admin', 'systemDicts')).toBe(true);
    expect(canAccessAdminTab('content_admin', 'notifications')).toBe(true);
    expect(canAccessAdminTab('content_admin', 'users')).toBe(false);
    expect(canAccessAdminTab('content_admin', 'records')).toBe(false);
  });

  it('数据分析只看到数据页签', () => {
    expect(canAccessAdminTab('data_admin', 'dashboard')).toBe(true);
    expect(canAccessAdminTab('data_admin', 'records')).toBe(true);
    expect(canAccessAdminTab('data_admin', 'charStats')).toBe(true);
    expect(canAccessAdminTab('data_admin', 'aiUsage')).toBe(true);
    expect(canAccessAdminTab('data_admin', 'users')).toBe(false);
    expect(canAccessAdminTab('data_admin', 'rules')).toBe(false);
  });

  it('客服只能只读查看用户管理', () => {
    expect(roleAdminDomains('support')).toEqual(['platform']);
    expect(canAccessAdminTab('support', 'users')).toBe(true);
    expect(canAccessAdminTab('support', 'systemParams')).toBe(false);
    expect(canAccessAdminTab('support', 'apiKeys')).toBe(false);
    expect(hasAdminPermission('support', 'platform.users.read')).toBe(true);
    expect(hasAdminPermission('support', 'platform.users.write')).toBe(false);
  });

  it('内容审核只能只读查看内容页签', () => {
    expect(roleAdminDomains('content_reviewer')).toEqual(['content']);
    expect(canAccessAdminTab('content_reviewer', 'systemDicts')).toBe(true);
    expect(canAccessAdminTab('content_reviewer', 'notifications')).toBe(true);
    expect(canAccessAdminTab('content_reviewer', 'rules')).toBe(true);
    expect(canAccessAdminTab('content_reviewer', 'users')).toBe(false);
    expect(hasAdminPermission('content_reviewer', 'content.rule.write')).toBe(false);
  });

  it('普通用户与未知角色没有任何后台分区', () => {
    expect(roleAdminDomains('user')).toEqual([]);
    expect(roleAdminDomains(null)).toEqual([]);
    expect(ALL_TABS.some((tab) => canAccessAdminTab('user', tab))).toBe(false);
  });
});
