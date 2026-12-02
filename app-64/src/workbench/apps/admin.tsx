import { lazy } from 'react';
import type { WorkbenchAppManifest } from '../types';

const AdminPage = lazy(() => import('@/pages/AdminPage'));

export const adminApp: WorkbenchAppManifest = {
  id: 'admin',
  title: '管理后台',
  blurb: '运营与规则配置',
  icon: 'shield',
  order: 90,
  enabled: (ctx) => ctx.isAdmin,
  basePath: '/apps/admin',
  homePath: '/apps/admin',
  // 启动台归入「业务」组；管理数据域，入口受 isAdmin 与服务端清单双重控制
  category: 'biz',
  permissions: ['admin'],
  routes: [{ path: '', name: '管理', element: AdminPage, requireAuth: true, requireAdmin: true, appNav: true }],
};
