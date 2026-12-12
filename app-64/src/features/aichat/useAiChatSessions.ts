/**
 * aichat 会话列表 hook：AI 聊天应用的左侧栏数据编排。
 * 职责：拉取分页会话、维护选中态、发送首条消息后把新会话插入列表。
 * 数据边界：服务端数据以 refresh 重新拉取为准，不在本地复制多份状态。
 */
import { useCallback, useEffect, useState } from 'react';
import {
  deleteAiConversation,
  listAiConversations,
  type AiConversationItem,
} from '@/services/ai';

export function useAiChatSessions() {
  const [sessions, setSessions] = useState<AiConversationItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [activeId, setActiveId] = useState<number | null>(null);
  const [deletingId, setDeletingId] = useState<number | null>(null);

  const refresh = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const page = await listAiConversations();
      setSessions(page.items);
    } catch {
      setError('会话列表加载失败，请重试');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  /**
   * 新会话落库后同步列表头部（乐观插入，服务端排序以后续 refresh 为准）；
   * activeId 为空时自动选中新会话，保证发送方与列表视图一致。
   * 入参只收发送侧已知字段（conversationId/title），其余字段用本地占位值：
   * aiRobotId=0、isTop=false、lastMessageTime=当前时间，均由下次 refresh 以服务端值为准。
   */
  const upsertNewSession = useCallback((session: { conversationId: number; title: string }) => {
    const item: AiConversationItem = {
      conversationId: session.conversationId,
      title: session.title,
      aiRobotId: 0,
      isTop: false,
      lastMessageTime: new Date().toISOString(),
    };
    setSessions((prev) => {
      if (prev.some((entry) => entry.conversationId === item.conversationId)) return prev;
      return [item, ...prev];
    });
    setActiveId((current) => current ?? item.conversationId);
  }, []);

  /**
   * 删除本人会话：服务端成功后才从列表移除；删除当前选中会话时清空 activeId，
   * 由消息 hook 回到「新会话」状态。失败向上抛，由调用方提示，不吞异常。
   */
  const deleteSession = useCallback(async (conversationId: number) => {
    setDeletingId(conversationId);
    try {
      await deleteAiConversation(conversationId);
      setSessions((prev) => prev.filter((entry) => entry.conversationId !== conversationId));
      setActiveId((current) => (current === conversationId ? null : current));
    } finally {
      setDeletingId(null);
    }
  }, []);

  return {
    sessions,
    loading,
    error,
    refresh,
    activeId,
    setActiveId,
    upsertNewSession,
    deleteSession,
    deletingId,
  };
}
