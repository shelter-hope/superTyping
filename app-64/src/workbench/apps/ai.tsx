import { lazy } from 'react';
import type { WorkbenchAppManifest } from '../types';

const AiChatPage = lazy(() => import('@/pages/AiChatPage'));
const AIAssistantPage = lazy(() => import('@/pages/AIAssistantPage'));

/**
 * AI 智能体：统一承载多会话对话与训练顾问（原 AI 助手 / AI 聊天合并）。
 * 默认首页为对话，训练摘要与建议作为二级页；后续接入独立智能体平台时
 * 只需替换本 manifest，不影响其他应用的 id 与路径。
 */
export const aiApp: WorkbenchAppManifest = {
  id: 'ai',
  title: 'AI 智能体',
  blurb: '多会话对话、训练摘要与建议',
  icon: 'bot',
  order: 40,
  enabled: (ctx) => !!ctx.user,
  basePath: '/apps/ai',
  homePath: '/apps/ai',
  category: 'ai',
  // 对话按登录用户鉴权；训练顾问需读取训练统计，故声明 stats
  permissions: ['stats'],
  routes: [
    { path: '', name: '对话', element: AiChatPage, requireAuth: true, appNav: true },
    { path: 'coach', name: '训练顾问', element: AIAssistantPage, requireAuth: true, appNav: true },
  ],
};
