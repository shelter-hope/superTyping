// @vitest-environment jsdom
/**
 * useConversationMessages 单测：历史倒序转正序、发送乐观气泡替换、失败占位与新会话回调。
 */
import { act, cleanup, renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const { listAiConversationMessages, postAiChat } = vi.hoisted(() => ({
  listAiConversationMessages: vi.fn(),
  postAiChat: vi.fn(),
}));

vi.mock('@/services/ai', () => ({ listAiConversationMessages, postAiChat }));

import { useConversationMessages } from './useConversationMessages';

const onNewSession = vi.fn();

beforeEach(() => {
  listAiConversationMessages.mockReset();
  postAiChat.mockReset();
  onNewSession.mockReset();
});

afterEach(cleanup);

describe('features/aichat useConversationMessages', () => {
  it('会话为空时不拉历史', async () => {
    const { result } = renderHook(() => useConversationMessages(null, onNewSession));
    expect(result.current.messages).toEqual([]);
    expect(result.current.loading).toBe(false);
    expect(listAiConversationMessages).not.toHaveBeenCalled();
  });

  it('进入会话把倒序历史反转成正序', async () => {
    listAiConversationMessages.mockResolvedValueOnce({
      items: [
        { messageId: 3, messageRole: 2, content: '助手' },
        { messageId: 2, messageRole: 1, content: '用户' },
        { messageId: 1, messageRole: 2, content: '旧助手' },
      ],
      total: 3,
      page: 1,
      pageSize: 50,
    });

    const { result } = renderHook(() => useConversationMessages(9, onNewSession));
    expect(result.current.loading).toBe(true);
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.messages.map((m) => m.messageId)).toEqual([1, 2, 3]);
    expect(listAiConversationMessages).toHaveBeenCalledWith(9);
  });

  it('历史加载失败给出重试提示，reload 重新拉取', async () => {
    listAiConversationMessages.mockRejectedValueOnce(new Error('network'));
    const { result } = renderHook(() => useConversationMessages(4, onNewSession));
    await waitFor(() => expect(result.current.loadError).toBe('消息加载失败，请重试'));

    listAiConversationMessages.mockResolvedValueOnce({
      items: [{ messageId: 1, messageRole: 1, content: 'hi' }],
      total: 1,
      page: 1,
      pageSize: 50,
    });
    act(() => result.current.reload());
    await waitFor(() => expect(result.current.messages).toEqual([{ messageId: 1, messageRole: 1, content: 'hi' }]));
    expect(result.current.loadError).toBeNull();
  });

  it('发送成功：乐观气泡被回复替换并通知新会话', async () => {
    listAiConversationMessages.mockResolvedValue({ items: [], total: 0, page: 1, pageSize: 50 });
    let resolveSend: ((value: { reply: string; conversationId: number; messageId: number }) => void) | undefined;
    postAiChat.mockImplementationOnce(
      () => new Promise((resolve) => {
        resolveSend = resolve;
      })
    );

    const { result } = renderHook(() => useConversationMessages(null, onNewSession));
    await waitFor(() => expect(result.current.loading).toBe(false));

    act(() => {
      void result.current.send('  你好  ');
    });
    expect(result.current.sending).toBe(true);
    expect(result.current.messages).toHaveLength(2);
    expect(result.current.messages[0]).toMatchObject({ messageRole: 1, content: '你好', settled: true });
    expect(result.current.messages[1]).toMatchObject({ messageRole: 2, content: '', settled: false });

    await act(async () => {
      resolveSend?.({ reply: '回复内容', conversationId: 77, messageId: 501 });
    });

    expect(postAiChat).toHaveBeenCalledWith('你好', undefined);
    expect(onNewSession).toHaveBeenCalledWith({ conversationId: 77, title: '你好' });
    expect(result.current.messages[1]).toMatchObject({ messageId: 501, messageRole: 2, content: '回复内容', settled: true });
    expect(result.current.sending).toBe(false);
  });

  it('发送失败：占位转为失败气泡并给出错误', async () => {
    listAiConversationMessages.mockResolvedValue({ items: [], total: 0, page: 1, pageSize: 50 });
    postAiChat.mockRejectedValueOnce(new Error('quota'));

    const { result } = renderHook(() => useConversationMessages(5, onNewSession));
    await waitFor(() => expect(result.current.loading).toBe(false));

    await act(async () => {
      await result.current.send('测试');
    });
    expect(result.current.sendError).toBe('发送失败，请检查网络后重试');
    const assistant = result.current.messages.find((m) => m.messageRole === 2);
    expect(assistant).toMatchObject({ content: '', settled: true, success: false });
    expect(result.current.sending).toBe(false);
  });

  it('空内容不发起请求', async () => {
    listAiConversationMessages.mockResolvedValue({ items: [], total: 0, page: 1, pageSize: 50 });
    const { result } = renderHook(() => useConversationMessages(1, onNewSession));
    await waitFor(() => expect(result.current.loading).toBe(false));

    await act(async () => {
      await result.current.send('   ');
    });
    expect(postAiChat).not.toHaveBeenCalled();
  });
});
