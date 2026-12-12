// @vitest-environment jsdom
/**
 * CoachChat 组件测试：单会话接线、首条消息创建新会话后接管 id、清空会话回到未落库态并提示。
 * 消息 hook、聊天面板与 toast 全部替身化，只验证本外壳的会话 id 状态流转。
 */
import { act, cleanup, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const state = vi.hoisted(() => ({
  messages: {} as Record<string, unknown>,
  toast: vi.fn(),
  calls: [] as { id: number | null; onNewSession: (session: { conversationId: number; title: string }) => void }[],
}));

vi.mock('@/hooks/use-toast', () => ({ useToast: () => ({ toast: state.toast }) }));
vi.mock('./useConversationMessages', () => ({
  useConversationMessages: (
    id: number | null,
    onNewSession: (session: { conversationId: number; title: string }) => void
  ) => {
    state.calls.push({ id, onNewSession });
    return state.messages;
  },
}));
vi.mock('./ChatPanel', () => ({
  ChatPanel: (props: { title: string; description?: string; onClear?: () => void }) => (
    <div data-testid="chat-panel" data-title={props.title} data-description={props.description}>
      <button type="button" onClick={props.onClear}>
        清空当前对话
      </button>
    </div>
  ),
}));

import { CoachChat } from './CoachChat';

beforeEach(() => {
  state.calls = [];
  state.toast.mockReset();
  state.messages = {
    messages: [],
    loading: false,
    loadError: null,
    sending: false,
    sendError: null,
    send: vi.fn(),
    reload: vi.fn(),
  };
});

afterEach(cleanup);

describe('features/aichat CoachChat', () => {
  it('以未落库会话初始化，并渲染标题与能力说明', () => {
    render(<CoachChat />);

    expect(state.calls[0].id).toBeNull();
    expect(screen.getByTestId('chat-panel').getAttribute('data-title')).toBe('AI 助手');
    expect(screen.getByTestId('chat-panel').getAttribute('data-description')).toContain('能读到你的历史记录');
  });

  it('首条消息创建新会话后接管 conversationId', () => {
    render(<CoachChat />);

    act(() => state.calls[0].onNewSession({ conversationId: 9, title: '新会话' }));

    expect(state.calls[state.calls.length - 1].id).toBe(9);
  });

  it('清空会话回到未落库态并提示', () => {
    render(<CoachChat />);

    act(() => state.calls[0].onNewSession({ conversationId: 9, title: '新会话' }));
    act(() => screen.getByRole('button', { name: '清空当前对话' }).click());

    expect(state.calls[state.calls.length - 1].id).toBeNull();
    expect(state.toast).toHaveBeenCalledWith({
      title: '已清空',
      description: '可重新开始对话（将使用新的会话）',
    });
  });
});
