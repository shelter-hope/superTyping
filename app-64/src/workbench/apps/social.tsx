import { lazy } from 'react';
import type { WorkbenchAppManifest } from '../types';

const MessageCenterPage = lazy(() => import('@/pages/MessageCenterPage'));
const FriendsPage = lazy(() => import('@/pages/FriendsPage'));
const ChatPage = lazy(() => import('@/pages/ChatPage'));

export const socialApp: WorkbenchAppManifest = {
  id: 'social',
  title: 'IM 即时通信',
  blurb: '消息、好友、私聊与群聊',
  icon: 'users',
  order: 30,
  enabled: (ctx) => !!ctx.user,
  basePath: '/apps/social',
  homePath: '/apps/social/messages',
  // 启动台归入「社交」组；数据域为好友关系（含个人资料展示）
  category: 'social',
  permissions: ['profile', 'friends'],
  routes: [
    // 应用根路径直接落到消息中心，避免访问 /apps/social 落空（F-14）
    { path: '', name: '消息', element: MessageCenterPage, requireAuth: true },
    { path: 'messages', name: '消息', element: MessageCenterPage, requireAuth: true, appNav: true },
    { path: 'friends', name: '好友', element: FriendsPage, requireAuth: true, appNav: true },
    { path: 'chat/:friendId', name: '聊天', element: ChatPage, requireAuth: true, immersive: true },
    { path: 'chat/group/:groupId', name: '群聊', element: ChatPage, requireAuth: true, immersive: true },
  ],
};
