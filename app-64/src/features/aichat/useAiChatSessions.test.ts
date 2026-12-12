// @vitest-environment jsdom
/**
 * useAiChatSessions 单测：列表拉取、异常态、新会话乐观插入与删除选中会话后的状态回退。
 */
import { act, cleanup, renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const { listAiConversations, deleteAiConversation } = vi.hoisted(() => ({
  listAiConversations: vi.fn(),
  deleteAiConversation: vi.fn(),
}));

vi.mock('@/services/ai', () => ({ listAiConversations, deleteAiConversation }));

import { useAiChatSessions } from './useAiChatSessions';

beforeEach(() => {
  listAiConversations.mockReset();
  deleteAiConversation.mockReset();
});

afterEach(cleanup);

describe('features/aichat useAiChatSessions', () => {
  it('挂载拉取会话列表并结束 loading', async () => {
    listAiConversations.mockResolvedValueOnce({
      items: [
        { conversationId: 1, title: '一', aiRobotId: 0, isTop: false },
        { conversationId: 2, title: '二', aiRobotId: 0, isTop: true },
      ],
      total: 2,
      page: 1,
      pageSize: 50,
    });

    const { result } = renderHook(() => useAiChatSessions());

    expect(result.current.loading).toBe(true);
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.sessions.map((s) => s.conversationId)).toEqual([1, 2]);
    expect(result.current.error).toBeNull();
  });

  it('拉取失败设置错误提示且不残留列表', async () => {
    listAiConversations.mockRejectedValueOnce(new Error('network'));

    const { result } = renderHook(() => useAiChatSessions());
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.error).toBe('会话列表加载失败，请重试');
    expect(result.current.sessions).toEqual([]);
  });

  it('新会话插入头部、去重，并在未选中时自动选中', async () => {
    listAiConversations.mockResolvedValueOnce({ items: [], total: 0, page: 1, pageSize: 50 });
    const { result } = renderHook(() => useAiChatSessions());
    await waitFor(() => expect(result.current.loading).toBe(false));

    act(() => result.current.upsertNewSession({ conversationId: 10, title: '新会话' }));
    expect(result.current.sessions).toHaveLength(1);
    expect(result.current.sessions[0]).toMatchObject({ conversationId: 10, title: '新会话', aiRobotId: 0, isTop: false });
    expect(result.current.activeId).toBe(10);

    act(() => result.current.setActiveId(2));
    act(() => result.current.upsertNewSession({ conversationId: 11, title: '另一会话' }));
    expect(result.current.activeId).toBe(2);
    expect(result.current.sessions.map((s) => s.conversationId)).toEqual([11, 10]);

    act(() => result.current.upsertNewSession({ conversationId: 11, title: '重复' }));
    expect(result.current.sessions).toHaveLength(2);
  });

  it('删除当前会话后清空选中并移除列表项', async () => {
    listAiConversations.mockResolvedValueOnce({
      items: [
        { conversationId: 1, title: '一', aiRobotId: 0, isTop: false },
        { conversationId: 2, title: '二', aiRobotId: 0, isTop: false },
      ],
      total: 2,
      page: 1,
      pageSize: 50,
    });
    const { result } = renderHook(() => useAiChatSessions());
    await waitFor(() => expect(result.current.loading).toBe(false));
    act(() => result.current.setActiveId(1));
    deleteAiConversation.mockResolvedValueOnce(undefined);

    await act(async () => {
      await result.current.deleteSession(1);
    });
    expect(deleteAiConversation).toHaveBeenCalledWith(1);
    expect(result.current.sessions.map((s) => s.conversationId)).toEqual([2]);
    expect(result.current.activeId).toBeNull();
    expect(result.current.deletingId).toBeNull();
  });

  it('删除失败向上抛出且保留列表项', async () => {
    listAiConversations.mockResolvedValueOnce({
      items: [{ conversationId: 1, title: '一', aiRobotId: 0, isTop: false }],
      total: 1,
      page: 1,
      pageSize: 50,
    });
    const { result } = renderHook(() => useAiChatSessions());
    await waitFor(() => expect(result.current.loading).toBe(false));
    deleteAiConversation.mockRejectedValueOnce(new Error('denied'));

    await act(async () => {
      await expect(result.current.deleteSession(1)).rejects.toThrow('denied');
    });
    expect(result.current.sessions).toHaveLength(1);
    expect(result.current.deletingId).toBeNull();
  });
});
