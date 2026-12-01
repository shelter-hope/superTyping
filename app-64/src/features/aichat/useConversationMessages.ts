/**
 * aichat 消息流 hook：当前会话的历史加载与发送编排。
 * 职责：进入会话拉历史（倒序转正序）、发送消息（用户气泡即时上屏 → 回复到达后替换 loading 占位）。
 * 副作用边界：onNewSession 回调由上层把新会话同步进列表；本 hook 不维护会话列表。
 */
import { useCallback, useEffect, useRef, useState } from 'react';
import {
  listAiConversationMessages,
  postAiChat,
  type AiChatMessageItem,
} from '@/services/ai';

/** 视图层消息：conversationId 为 0 表示尚未落库的新会话（首条回复到达后才产生真实会话）。 */
export interface ChatViewMessage extends AiChatMessageItem {
  /** 本地乐观上屏标记：true = 已送达后端，false = 回复生成中（气泡显示 loading）。 */
  settled?: boolean;
}

export function useConversationMessages(
  conversationId: number | null,
  onNewSession: (session: { conversationId: number; title: string }) => void
) {
  const [messages, setMessages] = useState<ChatViewMessage[]>([]);
  const [loading, setLoading] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);
  const [sendError, setSendError] = useState<string | null>(null);
  // 加载失败重试：会话 ID 未变时用它触发 effect 重跑
  const [reloadNonce, setReloadNonce] = useState(0);

  // 本 hook 刚创建出来的会话 ID：仅在「null → 新 id」这一跳跳过回拉，
  // 避免首条回复上屏后立刻清空重拉造成闪空白与重复请求
  const justCreatedIdRef = useRef<number | null>(null);

  // 进入会话拉取历史：倒序接口结果反转为正序时间流；切会话时清空旧状态防串流
  useEffect(() => {
    setSendError(null);
    if (conversationId == null) {
      setMessages([]);
      setLoadError(null);
      setLoading(false);
      return;
    }
    if (conversationId === justCreatedIdRef.current) {
      justCreatedIdRef.current = null;
      return;
    }
    setMessages([]);
    setLoading(true);
    setLoadError(null);
    let cancelled = false;
    listAiConversationMessages(conversationId)
      .then((page) => {
        if (cancelled) return;
        setMessages([...page.items].reverse());
      })
      .catch(() => {
        if (!cancelled) setLoadError('消息加载失败，请重试');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [conversationId, reloadNonce]);

  /** 发送消息：新会话（conversationId 为空）由首条回复携带 conversationId 落库。 */
  const send = useCallback(
    async (text: string) => {
      const content = text.trim();
      if (!content || sending) return;
      setSendError(null);
      setSending(true);
      // 乐观上屏：用户气泡立即出现，助手气泡以 settled=false 占位（「正在输入」态）
      const pendingId = -Date.now();
      setMessages((prev) => [
        ...prev,
        { messageId: pendingId - 1, messageRole: 1, content, settled: true },
        { messageId: pendingId, messageRole: 2, content: '', settled: false },
      ]);
      try {
        const response = await postAiChat(content, conversationId ?? undefined);
        if (conversationId == null) {
          // 新会话标题取首条消息截断（与后端 conversation_title 生成口径一致）；
          // 先登记新建 id，供上面的 effect 跳过回拉
          justCreatedIdRef.current = response.conversationId;
          onNewSession({ conversationId: response.conversationId, title: content.slice(0, 20) });
        }
        setMessages((prev) =>
          prev.map((message) =>
            message.messageId === pendingId
              ? { messageId: response.messageId ?? pendingId, messageRole: 2, content: response.reply, settled: true, success: true }
              : message
          )
        );
      } catch {
        // 失败占位替换为错误提示气泡；用户消息保留（内容未丢失，可重发）
        setMessages((prev) =>
          prev.map((message) =>
            message.messageId === pendingId
              ? { messageId: pendingId, messageRole: 2, content: '', settled: true, success: false }
              : message
          )
        );
        setSendError('发送失败，请检查网络后重试');
      } finally {
        setSending(false);
      }
    },
    [conversationId, sending, onNewSession]
  );

  return { messages, loading, loadError, sending, sendError, send, reload: () => setReloadNonce((n) => n + 1) };
}
