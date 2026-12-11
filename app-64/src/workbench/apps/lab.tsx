import { lazy } from 'react';
import type { WorkbenchAppManifest } from '../types';

const LabPage = lazy(() => import('@/pages/LabPage'));
const LabHistoryPage = lazy(() => import('@/pages/lab/LabHistoryPage'));

export const labApp: WorkbenchAppManifest = {
  id: 'lab',
  title: '群体智能实验室',
  blurb: '算法演示与实验快照历史',
  icon: 'flask',
  order: 20,
  enabled: true,
  basePath: '/apps/lab',
  homePath: '/apps/lab',
  // 独立「实验室」分组；实验快照不涉敏感数据域，故不声明 permissions
  category: 'lab',
  // 实验能力：生产构建默认不注册路由、不进入启动台，需 VITE_ENABLE_EXPERIMENTS=true 开启
  experimental: true,
  routes: [
    { path: '', name: '实验台', element: LabPage, appNav: true },
    { path: 'history', name: '历史', element: LabHistoryPage, requireAuth: true, appNav: true },
    { path: ':algorithmId', name: '算法', element: LabPage },
  ],
  activityProvider: async (ctx) => {
    if (!ctx.user) return [];
    try {
      const { fetchLabRuns } = await import('@/services/lab');
      const page = await fetchLabRuns({ page: 0, size: 5 });
      return (page.content || []).map((run) => ({
        id: `lab-run-${run.id}`,
        appId: 'lab',
        title: run.title || `实验 #${run.id}`,
        subtitle: `${run.algorithmId} · seed ${run.seed}`,
        href: '/apps/lab/history',
        at: run.createdAt || new Date().toISOString(),
      }));
    } catch {
      return [];
    }
  },
};
