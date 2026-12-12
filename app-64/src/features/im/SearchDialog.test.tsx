// @vitest-environment jsdom
/**
 * SearchDialog 组件测试：关键词校验、检索成功/空结果/失败、结果渲染兜底与跳转定位。
 * 消息检索服务与登录态 mock，路由用 MemoryRouter 观察跳转地址。
 */
import { MemoryRouter, useLocation } from 'react-router-dom';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { MessageDTO } from '@/types/database';

const mocks = vi.hoisted(() => ({
  searchMessages: vi.fn(),
  user: { userId: 1 } as { userId: number } | null,
}));

vi.mock('@/services/im', () => ({ searchMessages: mocks.searchMessages }));
vi.mock('@/contexts/AuthContext', () => ({ useAuth: () => ({ user: mocks.user }) }));

import { SearchDialog } from './SearchDialog';

function messageOf(patch: Partial<MessageDTO> = {}): MessageDTO {
  return {
    id: 10,
    senderId: 2,
    senderName: '好友甲',
    receiverId: 1,
    content: '搜索命中的消息',
    sendTime: '2026-12-12T09:30:00',
    isRead: false,
    type: 'text',
    ...patch,
  };
}

function LocationProbe() {
  const location = useLocation();
  return <div data-testid="location">{location.pathname + location.search}</div>;
}

function renderDialog() {
  const onOpenChange = vi.fn();
  render(
    <MemoryRouter initialEntries={['/apps/social/messages']}>
      <SearchDialog open onOpenChange={onOpenChange} />
      <LocationProbe />
    </MemoryRouter>
  );
  return { onOpenChange };
}

function submit(keyword: string) {
  fireEvent.change(screen.getByPlaceholderText('输入关键词（≤50字）'), { target: { value: keyword } });
  fireEvent.click(screen.getByRole('button', { name: /搜索/ }));
}

beforeEach(() => {
  mocks.searchMessages.mockReset();
  mocks.searchMessages.mockResolvedValue([]);
  mocks.user = { userId: 1 };
});

afterEach(cleanup);

describe('features/im SearchDialog', () => {
  it('关键词为空或仅空白时搜索按钮禁用且不发起请求', () => {
    renderDialog();
    expect((screen.getByRole('button', { name: /搜索/ }) as HTMLButtonElement).disabled).toBe(true);

    fireEvent.change(screen.getByPlaceholderText('输入关键词（≤50字）'), { target: { value: '   ' } });
    expect((screen.getByRole('button', { name: /搜索/ }) as HTMLButtonElement).disabled).toBe(true);
    expect(mocks.searchMessages).not.toHaveBeenCalled();
  });

  it('检索成功展示结果，单聊按收发方兜底名称', async () => {
    mocks.searchMessages.mockResolvedValue([
      messageOf({ id: 11, senderId: 1, receiverName: '对方乙', content: '我发出的' }),
      messageOf({ id: 12, senderId: 2, senderName: '好友甲', content: '对方发来的' }),
      messageOf({ id: 13, groupId: 7, groupName: '训练群', type: 'file', attachmentName: 'a.txt', sendTime: '' }),
      messageOf({ id: 14, senderId: 1, receiverId: 3, type: 'image' }),
    ]);
    renderDialog();

    submit('消息');

    await waitFor(() => expect(screen.getByText('我发出的')).toBeTruthy());
    expect(mocks.searchMessages).toHaveBeenCalledWith('消息');
    expect(screen.getByText('对方乙')).toBeTruthy();
    expect(screen.getByText('好友甲')).toBeTruthy();
    expect(screen.getByText('训练群')).toBeTruthy();
    expect(screen.getByText('[文件] a.txt')).toBeTruthy();
    expect(screen.getByText('[图片]')).toBeTruthy();
    // 名称缺省时用「对方」兜底
    expect(screen.getByText('对方')).toBeTruthy();
  });

  it('无结果时提示关键词并保持对话框打开', async () => {
    renderDialog();

    submit('不存在的词');

    await waitFor(() => expect(screen.getByText('没有找到包含「不存在的词」的消息。')).toBeTruthy());
  });

  it('检索失败展示错误提示', async () => {
    mocks.searchMessages.mockRejectedValue(new Error('boom'));
    renderDialog();

    submit('消息');

    await waitFor(() => expect(screen.getByText('搜索失败，请稍后重试')).toBeTruthy());
  });

  it('点击群聊结果跳转群会话并携带消息锚点', async () => {
    mocks.searchMessages.mockResolvedValue([messageOf({ id: 21, groupId: 7, groupName: '训练群' })]);
    const { onOpenChange } = renderDialog();

    submit('消息');
    await waitFor(() => expect(screen.getByText('训练群')).toBeTruthy());
    fireEvent.click(screen.getByRole('button', { name: /训练群/ }));

    expect(onOpenChange).toHaveBeenCalledWith(false);
    expect(screen.getByTestId('location').textContent).toBe('/apps/social/chat/group/7?msg=21');
  });

  it('点击单聊结果按对端用户 id 跳转', async () => {
    mocks.searchMessages.mockResolvedValue([
      messageOf({ id: 22, senderId: 2, receiverId: 1 }),
      messageOf({ id: 23, senderId: 1, receiverId: 3, receiverName: '好友乙' }),
    ]);
    renderDialog();

    submit('消息');
    await waitFor(() => expect(screen.getByRole('button', { name: /好友甲/ })).toBeTruthy());

    fireEvent.click(screen.getByRole('button', { name: /好友甲/ }));
    expect(screen.getByTestId('location').textContent).toBe('/apps/social/chat/2?msg=22');

    fireEvent.click(screen.getByRole('button', { name: /好友乙/ }));
    expect(screen.getByTestId('location').textContent).toBe('/apps/social/chat/3?msg=23');
  });

  it('未登录时单聊结果只关闭对话框不跳转', async () => {
    mocks.user = null;
    mocks.searchMessages.mockResolvedValue([messageOf({ id: 24, senderId: 2, receiverId: 1 })]);
    const { onOpenChange } = renderDialog();

    submit('消息');
    await waitFor(() => expect(screen.getByRole('button', { name: /好友甲/ })).toBeTruthy());
    fireEvent.click(screen.getByRole('button', { name: /好友甲/ }));

    expect(onOpenChange).toHaveBeenCalledWith(false);
    expect(screen.getByTestId('location').textContent).toBe('/apps/social/messages');
  });
});
