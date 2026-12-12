// @vitest-environment jsdom
/**
 * ForwardDialog 组件测试：好友/群聊列表加载、分类切换、转发成功与失败、空态与草稿消息禁用。
 * IM 服务与好友接口全部 mock，只验证对话框自身的目标选择与回执编排。
 */
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { FriendResponseDTO, GroupDTO, MessageDTO } from '@/types/database';

const mocks = vi.hoisted(() => ({
  getFriendList: vi.fn(),
  getMyGroups: vi.fn(),
  forwardMessage: vi.fn(),
}));

vi.mock('@/services/friends', () => ({ getFriendList: mocks.getFriendList }));
vi.mock('@/services/im', () => ({ getMyGroups: mocks.getMyGroups, forwardMessage: mocks.forwardMessage }));

import { ForwardDialog } from './ForwardDialog';

const friends: FriendResponseDTO[] = [
  { id: 1, userId: 2, username: '好友甲' },
  { id: 2, userId: 3, username: '好友乙' },
];
const groups: GroupDTO[] = [{ id: 7, name: '训练群', ownerId: 1, memberCount: 3 }];

function messageOf(patch: Partial<MessageDTO> = {}): MessageDTO {
  return {
    id: 5,
    senderId: 2,
    senderName: '好友甲',
    receiverId: 1,
    content: '转发内容',
    sendTime: '2026-12-12T10:00:00',
    isRead: false,
    type: 'text',
    ...patch,
  };
}

function renderDialog(patch: { message?: MessageDTO | null; open?: boolean } = {}) {
  const onOpenChange = vi.fn();
  const onForwarded = vi.fn();
  render(
    <ForwardDialog
      message={patch.message === undefined ? messageOf() : patch.message}
      open={patch.open ?? true}
      onOpenChange={onOpenChange}
      onForwarded={onForwarded}
    />
  );
  return { onOpenChange, onForwarded };
}

beforeEach(() => {
  Object.values(mocks).forEach((mock) => mock.mockReset());
  mocks.getFriendList.mockResolvedValue(friends);
  mocks.getMyGroups.mockResolvedValue(groups);
  mocks.forwardMessage.mockResolvedValue(undefined);
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe('features/im ForwardDialog', () => {
  it('关闭状态不加载列表', () => {
    renderDialog({ open: false });

    expect(mocks.getFriendList).not.toHaveBeenCalled();
    expect(screen.queryByText('转发消息')).toBeNull();
  });

  it('打开后加载好友与群聊，展示消息摘要与数量', async () => {
    renderDialog();

    expect(screen.getByText('转发消息')).toBeTruthy();
    expect(screen.getByText('转发内容')).toBeTruthy();

    await waitFor(() => expect(screen.getByRole('button', { name: /好友甲/ })).toBeTruthy());
    expect(screen.getByRole('button', { name: /好友乙/ })).toBeTruthy();
    expect(screen.getByRole('tab', { name: /好友/ })).toBeTruthy();
    expect(screen.getByRole('tab', { name: /群聊/ })).toBeTruthy();
  });

  it('选择好友转发后关闭并回调成功', async () => {
    const { onOpenChange, onForwarded } = renderDialog();
    await waitFor(() => expect(screen.getByRole('button', { name: /好友甲/ })).toBeTruthy());

    fireEvent.click(screen.getByRole('button', { name: /好友甲/ }));

    await waitFor(() => expect(mocks.forwardMessage).toHaveBeenCalledWith(5, 2, undefined));
    expect(onOpenChange).toHaveBeenCalledWith(false);
    expect(onForwarded).toHaveBeenCalledTimes(1);
  });

  it('切换到群聊页签后按群 id 转发', async () => {
    const { onOpenChange, onForwarded } = renderDialog();
    await waitFor(() => expect(screen.getByRole('tab', { name: /好友/ })).toBeTruthy());

    fireEvent.mouseDown(screen.getByRole('tab', { name: /群聊/ }));

    await waitFor(() => expect(screen.getByRole('button', { name: /训练群/ })).toBeTruthy());
    fireEvent.click(screen.getByRole('button', { name: /训练群/ }));

    await waitFor(() => expect(mocks.forwardMessage).toHaveBeenCalledWith(5, undefined, 7));
    expect(onOpenChange).toHaveBeenCalledWith(false);
    expect(onForwarded).toHaveBeenCalledTimes(1);
  });

  it('转发失败展示错误并保持对话框打开', async () => {
    mocks.forwardMessage.mockRejectedValue(new Error('转发过于频繁'));
    const { onOpenChange, onForwarded } = renderDialog();
    await waitFor(() => expect(screen.getByRole('button', { name: /好友甲/ })).toBeTruthy());

    fireEvent.click(screen.getByRole('button', { name: /好友甲/ }));

    await waitFor(() => expect(screen.getByText('转发过于频繁')).toBeTruthy());
    expect(onOpenChange).not.toHaveBeenCalled();
    expect(onForwarded).not.toHaveBeenCalled();
  });

  it('非 Error 异常回退到通用失败文案', async () => {
    mocks.forwardMessage.mockRejectedValue('network');
    renderDialog();
    await waitFor(() => expect(screen.getByRole('button', { name: /好友甲/ })).toBeTruthy());

    fireEvent.click(screen.getByRole('button', { name: /好友甲/ }));

    await waitFor(() => expect(screen.getByText('转发失败，请稍后重试')).toBeTruthy());
  });

  it('列表加载失败展示错误', async () => {
    mocks.getMyGroups.mockRejectedValue(new Error('boom'));
    renderDialog();

    await waitFor(() => expect(screen.getByText('无法加载好友与群聊列表')).toBeTruthy());
  });

  it('好友与群聊为空时给出空态', async () => {
    mocks.getFriendList.mockResolvedValue([]);
    mocks.getMyGroups.mockResolvedValue([]);
    renderDialog();

    await waitFor(() => expect(screen.getByText('暂无好友')).toBeTruthy());
    fireEvent.mouseDown(screen.getByRole('tab', { name: /群聊/ }));
    await waitFor(() => expect(screen.getByText('暂无群聊，先去创建一个。')).toBeTruthy());
  });

  it('草稿消息不可转发，只提示等待发送成功', () => {
    renderDialog({ message: messageOf({ id: -1 }) });

    expect(screen.getByText('请等待消息发送成功后再转发。')).toBeTruthy();
    expect(screen.queryByRole('tab', { name: /好友/ })).toBeNull();
  });
});
