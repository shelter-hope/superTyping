import { lazy } from 'react';
import type { WorkbenchAppManifest } from '../types';

const AiChatPage = lazy(() => import('@/pages/AiChatPage'));

export const aichatApp: WorkbenchAppManifest = {
  id: 'aichat',
  title: 'AI 聊天',
  blurb: '多会话对话与历史回看',
  icon: 'messages-square',
  // 与 assistant（40）相邻：同属「AI」组，聊天应用排在助手之后
  order: 45,
  enabled: (ctx) => !!ctx.user,
  basePath: '/apps/aichat',
  homePath: '/apps/aichat',
  category: 'ai',
  // 会话/消息接口按登录用户鉴权，只需用户身份数据域
  permissions: ['profile'],
  routes: [{ path: '', name: '聊天', element: AiChatPage, requireAuth: true }],
};
