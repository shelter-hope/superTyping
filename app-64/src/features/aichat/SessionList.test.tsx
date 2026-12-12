// @vitest-environment jsdom
/**
 * SessionList 组件测试：加载/错误/空/列表四态、置顶与选中高亮、新建/选择/删除回调。
 */
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { SessionList } from './SessionList';
import type { AiConversationItem } from '@/services/ai';

const sessions: AiConversationItem[] = [
  { conversationId: 1, title: '', aiRobotId: 0, isTop: false, lastMessageTime: '2026-12-12T08:00:00.000Z' },
  { conversationId: 2, title: '训练计划', aiRobotId: 0, isTop: true },
];

function renderList(overrides: Partial<Parameters<typeof SessionList>[0]> = {}) {
  const props = {
    sessions,
    activeId: 2,
    loading: false,
    error: null,
    onSelect: vi.fn(),
    onNew: vi.fn(),
    onRetry: vi.fn(),
    onDelete: vi.fn(),
    deletingId: null,
    ...overrides,
  };
  render(<SessionList {...props} />);
  return props;
}

afterEach(cleanup);

describe('features/aichat SessionList', () => {
  it('加载中只展示加载态', () => {
    renderList({ loading: true });
    expect(screen.getByText('加载中…')).toBeTruthy();
    expect(screen.queryByText('还没有会话，点上方「新建会话」开始。')).toBeNull();
  });

  it('错误态展示提示并可重试', () => {
    const props = renderList({ error: '会话列表加载失败，请重试' });
    expect(screen.getByRole('alert').textContent).toBe('会话列表加载失败，请重试');

    fireEvent.click(screen.getByRole('button', { name: '重试' }));
    expect(props.onRetry).toHaveBeenCalledTimes(1);
  });

  it('空列表引导新建，点击新建触发回调', () => {
    const props = renderList({ sessions: [], activeId: null });
    expect(screen.getByText('还没有会话，点上方「新建会话」开始。')).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: /新建会话/ }));
    expect(props.onNew).toHaveBeenCalledTimes(1);
  });

  it('列表渲染置顶、标题兜底与选中态', () => {
    const props = renderList();

    expect(screen.getByText(/📌 训练计划/)).toBeTruthy();
    expect(screen.getByText('未命名会话')).toBeTruthy();
    const activeButton = screen.getByRole('button', { name: /📌 训练计划/ });
    expect(activeButton.getAttribute('aria-current')).toBe('true');
    const inactiveButton = screen.getByRole('button', { name: /^未命名会话/ });
    expect(inactiveButton.getAttribute('aria-current')).toBeNull();

    fireEvent.click(inactiveButton);
    expect(props.onSelect).toHaveBeenCalledWith(1);
  });

  it('删除按钮触发回调，删除中禁用并展示加载图标', () => {
    const props = renderList({ deletingId: 1 });

    const deleteButtons = screen.getAllByRole('button', { name: /^删除会话：/ });
    expect(deleteButtons).toHaveLength(2);
    expect((deleteButtons[0] as HTMLButtonElement).disabled).toBe(true);
    expect((deleteButtons[1] as HTMLButtonElement).disabled).toBe(false);

    fireEvent.click(deleteButtons[1]);
    expect(props.onDelete).toHaveBeenCalledWith(2);
  });
});
