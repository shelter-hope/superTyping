import { lazy } from 'react';
import type { WorkbenchAppManifest } from '../types';

const CivPage = lazy(() => import('@/pages/CivPage'));

export const civApp: WorkbenchAppManifest = {
  id: 'civ',
  title: '文明树',
  blurb: '3D 技术文明时间轴：从用火到星际',
  icon: 'git-branch',
  order: 25,
  enabled: true,
  basePath: '/apps/civ',
  homePath: '/apps/civ',
  // 独立子产品：保留 /apps/civ 直链与独立部署，不进入主线启动台与切换器
  hiddenFromLauncher: true,
  // 独立「文明」分组；全屏 3D 场景隐藏应用内导航与页脚
  category: 'civ',
  routes: [
    { path: '', name: '文明树', element: CivPage, immersive: true },
  ],
};
