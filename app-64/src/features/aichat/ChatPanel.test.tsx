// @vitest-environment jsdom
/**
 * ChatPanel 组件测试：加载/错误/空态四分支、双角色气泡与思考/失败态、输入发送与快捷键、
 * 窄屏返回与清空会话按钮的显隐和禁用。纯展示组件，不触达任何服务。
 */
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { ChatPanel } from './ChatPanel';
import { SUGGESTIONS } from './format';
import type { ChatViewMessage } from './useConversationMessages';

function messageOf(patch: Partial<ChatViewMessage> = {}): ChatViewMessage {
  return {
    messageId: 1,
    messageRole: 2,
    content: '助手回复',
    sendTime: '2026-12-12T09:30:00',
    ...patch,
  };
}

function renderPanel(overrides: Partial<Parameters<typeof ChatPanel>[0]> = {}) {
  const props = {
    title: 'AI 助手',
    messages: [] as ChatViewMessage[],
    loading: false,
    loadError: null,
    sending: false,
    sendError: null,
    onSend: vi.fn(),
    onRetryLoad: vi.fn(),
    ...overrides,
  };
  render(<ChatPanel {...props} />);
  return props;
}

afterEach(cleanup);

describe('features/aichat ChatPanel', () => {
  it('加载中展示加载文案，不展示推荐问题', () => {
    renderPanel({ loading: true });

    expect(screen.getByText('消息加载中…')).toBeTruthy();
    expect(screen.queryByText(SUGGESTIONS[0])).toBeNull();
  });

  it('加载失败展示错误并可重试', () => {
    const props = renderPanel({ loadError: '历史消息加载失败' });

    expect(screen.getByRole('alert').textContent).toBe('历史消息加载失败');
    fireEvent.click(screen.getByRole('button', { name: '重试' }));
    expect(props.onRetryLoad).toHaveBeenCalledTimes(1);
  });

  it('空会话展示推荐问题，点击填入输入框', () => {
    renderPanel();

    fireEvent.click(screen.getByRole('button', { name: SUGGESTIONS[1] }));

    expect((screen.getByLabelText('消息输入框') as HTMLTextAreaElement).value).toBe(SUGGESTIONS[1]);
  });

  it('双角色气泡：用户气泡、助手正常/思考中/失败三态', () => {
    renderPanel({
      messages: [
        messageOf({ messageId: 1, messageRole: 1, content: '用户提问' }),
        messageOf({ messageId: 2, messageRole: 2, content: '正常回复' }),
        messageOf({ messageId: 3, messageRole: 2, content: '生成中', settled: false }),
        messageOf({ messageId: 4, messageRole: 2, content: '失败内容', success: false }),
      ],
    });

    expect(screen.getByText('用户提问')).toBeTruthy();
    expect(screen.getByText('正常回复')).toBeTruthy();
    expect(screen.getByText('思考中 · THINKING')).toBeTruthy();
    expect(screen.getByText('本次回复生成失败，请重新发送')).toBeTruthy();
    expect(screen.queryByText('失败内容')).toBeNull();
  });

  it('点击发送提交去空格内容并清空输入框', () => {
    const props = renderPanel();

    fireEvent.change(screen.getByLabelText('消息输入框'), { target: { value: '  帮我分析  ' } });
    fireEvent.click(screen.getByRole('button', { name: '发送' }));

    expect(props.onSend).toHaveBeenCalledWith('帮我分析');
    expect((screen.getByLabelText('消息输入框') as HTMLTextAreaElement).value).toBe('');
  });

  it('Enter 发送，Shift+Enter 换行不发送，空内容不发送', () => {
    const props = renderPanel();
    const textarea = screen.getByLabelText('消息输入框');

    fireEvent.change(textarea, { target: { value: '回车发送' } });
    fireEvent.keyDown(textarea, { key: 'Enter', shiftKey: true });
    expect(props.onSend).not.toHaveBeenCalled();

    fireEvent.keyDown(textarea, { key: 'Enter' });
    expect(props.onSend).toHaveBeenCalledWith('回车发送');

    fireEvent.keyDown(screen.getByLabelText('消息输入框'), { key: 'Enter' });
    expect(props.onSend).toHaveBeenCalledTimes(1);
  });

  it('发送中禁用输入与按钮，并展示发送错误', () => {
    renderPanel({ sending: true, sendError: '发送失败，请重试' });

    expect((screen.getByLabelText('消息输入框') as HTMLTextAreaElement).disabled).toBe(true);
    expect((screen.getByRole('button', { name: '发送' }) as HTMLButtonElement).disabled).toBe(true);
    expect(screen.getByRole('alert').textContent).toBe('发送失败，请重试');
  });

  it('传入 onBack 时展示窄屏返回按钮', () => {
    const onBack = vi.fn();
    renderPanel({ onBack });

    fireEvent.click(screen.getByRole('button', { name: /会话/ }));
    expect(onBack).toHaveBeenCalledTimes(1);
  });

  it('有消息且传入 onClear 时展示清空会话，发送中禁用', () => {
    const onClear = vi.fn();
    const { rerender } = render(
      <ChatPanel
        title="AI 助手"
        messages={[messageOf()]}
        loading={false}
        loadError={null}
        sending={false}
        sendError={null}
        onSend={vi.fn()}
        onRetryLoad={vi.fn()}
        onClear={onClear}
      />
    );

    fireEvent.click(screen.getByRole('button', { name: '清空会话' }));
    expect(onClear).toHaveBeenCalledTimes(1);

    rerender(
      <ChatPanel
        title="AI 助手"
        messages={[messageOf()]}
        loading={false}
        loadError={null}
        sending
        sendError={null}
        onSend={vi.fn()}
        onRetryLoad={vi.fn()}
        onClear={onClear}
      />
    );
    expect((screen.getByRole('button', { name: '清空会话' }) as HTMLButtonElement).disabled).toBe(true);
  });

  it('无消息时不展示清空会话，标题与说明可见', () => {
    renderPanel({ description: '通过后端配置的模型回答' });

    expect(screen.getByRole('heading', { name: 'AI 助手' })).toBeTruthy();
    expect(screen.getByText('通过后端配置的模型回答')).toBeTruthy();
    expect(screen.queryByRole('button', { name: '清空会话' })).toBeNull();
  });
});
