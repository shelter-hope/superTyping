/**
 * 会话失效事件：db/client 只负责底层令牌清理，无法直接操作 React 状态。
 * 通过该轻量事件通知 AuthContext 清空用户信息并跳转登录，避免“假登录”（全栈排查 F-03）。
 */
type SessionExpiredHandler = () => void;

const handlers = new Set<SessionExpiredHandler>();

export function subscribeSessionExpired(handler: SessionExpiredHandler): () => void {
  handlers.add(handler);
  return () => {
    handlers.delete(handler);
  };
}

export function emitSessionExpired(): void {
  handlers.forEach((handler) => {
    try {
      handler();
    } catch (error) {
      console.error('处理会话失效事件失败:', error);
    }
  });
}
