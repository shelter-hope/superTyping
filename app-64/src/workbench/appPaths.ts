/**
 * 工作台应用的正式访问路径。
 * 业务代码统一引用这里，避免继续硬编码 /chat、/messages 等旧别名而多一次重定向（全栈排查 F-17）。
 */
export const SOCIAL_PATHS = {
  messages: '/apps/social/messages',
  friends: '/apps/social/friends',
  chat: (friendId: number | string) => `/apps/social/chat/${friendId}`,
  groupChat: (groupId: number | string) => `/apps/social/chat/group/${groupId}`,
};
