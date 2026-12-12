// @vitest-environment jsdom
/**
 * AiChatApp 组件测试：会话列表与聊天面板接线、窄屏单栏切换、新建/选择/删除会话与删除失败提示。
 * 两个数据 hook 与子组件全部替身化，只验证本组件的状态编排与回调转发。
 */
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const hooks = vi.hoisted(() => ({
  sessions: {} as Record<string, unknown>,
  messages: {} as Record<string, unknown>,
}));

vi.mock('./SessionList', () => ({
  SessionList: (props: {
    onSelect: (id: number) => void;
    onNew: () => void;
    onRetry: () => void;
    onDelete: (id: number) => void;
  }) => (
    <div data-testid="session-list">
      <button type="button" onClick={() => props.onSelect(1)}>
        选择会话一
      </button>
      <button type="button" onClick={props.onNew}>
        新建会话
      </button>
      <button type="button" onClick={props.onRetry}>
        重试列表
      </button>
      <button type="button" onClick={() => props.onDelete(2)}>
        删除会话二
      </button>
    </div>
  ),
}));
vi.mock('./ChatPanel', () => ({
  ChatPanel: (props: { title: string; onSend: (text: string) => void; onRetryLoad: () => void; onBack?: () => void }) => (
    <div data-testid="chat-panel" data-title={props.title}>
      <button type="button" onClick={() => props.onSend('你好')}>
        发送消息
      </button>
      <button type="button" onClick={props.onRetryLoad}>
        重试加载
      </button>
      <button type="button" onClick={props.onBack}>
        返回列表
      </button>
    </div>
  ),
}));
vi.mock('./useAiChatSessions', () => ({ useAiChatSessions: () => hooks.sessions }));
vi.mock('./useConversationMessages', () => ({ useConversationMessages: () => hooks.messages }));

import { AiChatApp } from './AiChatApp';

function baseSessions(patch: Record<string, unknown> = {}) {
  return {
    sessions: [{ conversationId: 1, title: '训练会话', aiRobotId: 0, isTop: false }],
    loading: false,
    error: null,
    refresh: vi.fn(),
    activeId: 1,
    setActiveId: vi.fn(),
    upsertNewSession: vi.fn(),
    deleteSession: vi.fn().mockResolvedValue(undefined),
    deletingId: null,
    ...patch,
  };
}

function baseMessages() {
  return {
    messages: [],
    loading: false,
    loadError: null,
    sending: false,
    sendError: null,
    send: vi.fn().mockResolvedValue(undefined),
    reload: vi.fn(),
  };
}

beforeEach(() => {
  hooks.sessions = baseSessions();
  hooks.messages = baseMessages();
  vi.spyOn(window, 'confirm').mockReturnValue(true);
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe('features/aichat AiChatApp', () => {
  it('默认展示列表栏，选中会话切换到聊天栏并回传 id', () => {
    render(<AiChatApp />);

    const listWrapper = screen.getByTestId('session-list').parentElement as HTMLElement;
    const chatWrapper = screen.getByTestId('chat-panel').parentElement as HTMLElement;
    expect(listWrapper.className).toContain('flex');
    expect(chatWrapper.className).toContain('hidden');

    fireEvent.click(screen.getByRole('button', { name: '选择会话一' }));

    expect(hooks.sessions.setActiveId).toHaveBeenCalledWith(1);
    expect(chatWrapper.className).not.toContain('hidden');
  });

  it('新建会话清空选中并切到聊天栏，标题回退为新会话', () => {
    hooks.sessions = baseSessions({ activeId: null });
    render(<AiChatApp />);

    expect(screen.getByTestId('chat-panel').getAttribute('data-title')).toBe('新会话');

    fireEvent.click(screen.getByRole('button', { name: '新建会话' }));
    expect(hooks.sessions.setActiveId).toHaveBeenCalledWith(null);
    expect((screen.getByTestId('chat-panel').parentElement as HTMLElement).className).not.toContain('hidden');
  });

  it('选中会话有标题时展示其标题', () => {
    render(<AiChatApp />);
    expect(screen.getByTestId('chat-panel').getAttribute('data-title')).toBe('训练会话');
  });

  it('删除确认后调用删除，取消则不调用', () => {
    render(<AiChatApp />);

    fireEvent.click(screen.getByRole('button', { name: '删除会话二' }));
    expect(window.confirm).toHaveBeenCalledTimes(1);
    expect(hooks.sessions.deleteSession).toHaveBeenCalledWith(2);

    vi.mocked(window.confirm).mockReturnValue(false);
    fireEvent.click(screen.getByRole('button', { name: '删除会话二' }));
    expect(hooks.sessions.deleteSession).toHaveBeenCalledTimes(1);
  });

  it('删除失败时弹窗告警', async () => {
    hooks.sessions = baseSessions({ deleteSession: vi.fn().mockRejectedValue(new Error('boom')) });
    const alertSpy = vi.spyOn(window, 'alert').mockImplementation(() => undefined);
    render(<AiChatApp />);

    fireEvent.click(screen.getByRole('button', { name: '删除会话二' }));

    await act(async () => {
      await Promise.resolve();
    });
    expect(alertSpy).toHaveBeenCalledWith('删除失败，请稍后重试');
  });

  it('列表重试、发送消息、加载重试与返回列表均转发到对应回调', () => {
    render(<AiChatApp />);

    fireEvent.click(screen.getByRole('button', { name: '重试列表' }));
    expect(hooks.sessions.refresh).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole('button', { name: '发送消息' }));
    expect(hooks.messages.send).toHaveBeenCalledWith('你好');

    fireEvent.click(screen.getByRole('button', { name: '重试加载' }));
    expect(hooks.messages.reload).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole('button', { name: '返回列表' }));
    expect((screen.getByTestId('chat-panel').parentElement as HTMLElement).className).toContain('hidden');
  });
});
