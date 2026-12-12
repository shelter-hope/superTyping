import { lazy } from 'react';
import type { RouteConfig } from '@/routes';
import { isExperimentalEnabled, workbenchApps } from './registry';

const LauncherPage = lazy(() => import('@/pages/LauncherPage'));
const LoginPage = lazy(() => import('@/pages/LoginPage'));
const RegisterPage = lazy(() => import('@/pages/RegisterPage'));
const LegalPage = lazy(() => import('@/pages/LegalPage'));
const DeveloperDocsPage = lazy(() => import('@/pages/DeveloperDocsPage'));
const NotFoundPage = lazy(() => import('@/pages/NotFoundPage'));

function alias(from: string, to: string, immersive = false): RouteConfig {
  return {
    name: `alias:${from}`,
    path: from,
    element: lazy(() =>
      import('./LegacyRedirect').then((mod) => ({
        default: function BoundAlias() {
          return <mod.default to={to} />;
        },
      }))
    ),
    visible: false,
    immersive,
  };
}

/** 工作台路由：启动器 + /apps/* + 旧路径别名。 */
export function buildWorkbenchRoutes(): RouteConfig[] {
  const experimentsEnabled = isExperimentalEnabled();
  const appRoutes: RouteConfig[] = [];
  for (const app of workbenchApps) {
    // 实验能力默认不注册路由：生产构建里 /apps/lab 及其别名应直接落 404
    if (app.experimental && !experimentsEnabled) continue;
    for (const route of app.routes) {
      const fullPath = route.path ? `${app.basePath}/${route.path}` : app.basePath;
      appRoutes.push({
        name: `${app.title}/${route.name}`,
        path: fullPath,
        element: route.element,
        requireAuth: route.requireAuth,
        requireAdmin: route.requireAdmin,
        // Manifest 声明的沉浸式标记必须透传，壳层按当前匹配路由判定，避免路径子串猜测（F-15）
        immersive: route.immersive,
        visible: false,
      });
    }
  }

  const legacy: RouteConfig[] = [
    alias('/prepare', '/apps/typing/prepare'),
    alias('/game', '/apps/typing/game', true),
    alias('/result', '/apps/typing/result'),
    alias('/profile', '/apps/typing/profile'),
    alias('/trends', '/apps/typing/trends'),
    alias('/leaderboard', '/apps/typing/leaderboard'),
    alias('/dictionary', '/apps/typing/dictionary'),
    ...(experimentsEnabled
      ? [alias('/lab', '/apps/lab'), alias('/lab/:algorithmId', '/apps/lab/:algorithmId')]
      : []),
    alias('/ai-assistant', '/apps/ai/coach'),
    // AI 助手与 AI 聊天合并为 AI 智能体：旧入口保留，分别落到对话与训练顾问
    alias('/apps/aichat', '/apps/ai'),
    alias('/apps/assistant', '/apps/ai/coach'),
    alias('/messages', '/apps/social/messages'),
    alias('/friends', '/apps/social/friends'),
    alias('/chat/:friendId', '/apps/social/chat/:friendId', true),
    alias('/chat/group/:groupId', '/apps/social/chat/group/:groupId', true),
    // 设置并入键域二级页
    alias('/apps/settings', '/apps/typing/settings'),
    alias('/settings', '/apps/typing/settings'),
    alias('/admin', '/apps/admin'),
  ];

  return [
    {
      name: '启动器',
      path: '/',
      element: LauncherPage,
      requireAuth: false,
      visible: false,
    },
    {
      // 启动台一级入口：与 / 共用页面组件，语义上作为工作台应用目录的正式地址
      name: '启动台',
      path: '/apps',
      element: LauncherPage,
      requireAuth: false,
      visible: false,
    },
    {
      name: '登录',
      path: '/login',
      element: LoginPage,
      requireAuth: false,
      visible: false,
    },
    {
      name: '注册',
      path: '/register',
      element: RegisterPage,
      requireAuth: false,
      visible: false,
    },
    {
      // 法务文本对外公开：登录前即可查看，组件按路径区分用户协议/隐私政策
      name: '用户协议',
      path: '/legal/terms',
      element: LegalPage,
      requireAuth: false,
      visible: false,
    },
    {
      name: '隐私政策',
      path: '/legal/privacy',
      element: LegalPage,
      requireAuth: false,
      visible: false,
    },
    {
      // 开放接口文档对外公开：集成方登录前即可查阅，内容与网关开放 API 契约保持一致
      name: '开放接口文档',
      path: '/developers/open-api',
      element: DeveloperDocsPage,
      requireAuth: false,
      visible: false,
    },
    ...appRoutes,
    ...legacy,
    {
      name: '404',
      path: '*',
      element: NotFoundPage,
      requireAuth: false,
      visible: false,
    },
  ];
}
