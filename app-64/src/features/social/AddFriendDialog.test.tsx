// @vitest-environment jsdom
/**
 * AddFriendDialog 测试：搜索校验与结果渲染、发送请求成功/重复/失败提示、关闭重置与附加消息计数。
 * 好友服务与 toast 替身化，验证弹窗自身的状态机与用户反馈。
 */
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { FriendResponseDTO } from '@/types/database';

const mocks = vi.hoisted(() => ({
  searchUsers: vi.fn(),
  sendFriendRequest: vi.fn(),
  toast: vi.fn(),
}));

vi.mock('@/services/friends', () => ({
  searchUsers: mocks.searchUsers,
  sendFriendRequest: mocks.sendFriendRequest,
}));
vi.mock('@/hooks/use-toast', () => ({ useToast: () => ({ toast: mocks.toast }) }));

import { AddFriendDialog } from './AddFriendDialog';

const results: FriendResponseDTO[] = [
  { id: 5, userId: 5, username: '小明' },
  { id: 6, username: '无 userId 用户' } as FriendResponseDTO,
];

function renderDialog(open = true) {
  const onOpenChange = vi.fn();
  const onSent = vi.fn();
  render(<AddFriendDialog open={open} onOpenChange={onOpenChange} onSent={onSent} />);
  return { onOpenChange, onSent };
}

async function search(keyword: string) {
  fireEvent.change(screen.getByPlaceholderText('输入用户名或昵称'), { target: { value: keyword } });
  fireEvent.click(screen.getByRole('button', { name: /搜索/ }));
}

beforeEach(() => {
  mocks.searchUsers.mockReset().mockResolvedValue(results);
  mocks.sendFriendRequest.mockReset().mockResolvedValue(undefined);
  mocks.toast.mockReset();
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe('features/social AddFriendDialog', () => {
  it('关闭状态不渲染内容', () => {
    renderDialog(false);

    expect(screen.queryByText('添加好友')).toBeNull();
  });

  it('空白关键词不发起搜索，初始展示输入提示', () => {
    renderDialog();
    expect(screen.getByText('输入关键词后回车搜索。')).toBeTruthy();

    fireEvent.change(screen.getByPlaceholderText('输入用户名或昵称'), { target: { value: '   ' } });
    fireEvent.click(screen.getByRole('button', { name: /搜索/ }));

    expect(mocks.searchUsers).not.toHaveBeenCalled();
  });

  it('搜索中禁用按钮，命中后展示用户与 UID 兜底', async () => {
    let resolve!: (value: FriendResponseDTO[]) => void;
    mocks.searchUsers.mockReturnValue(new Promise((r) => (resolve = r)));
    renderDialog();

    fireEvent.change(screen.getByPlaceholderText('输入用户名或昵称'), { target: { value: '小' } });
    fireEvent.click(screen.getByRole('button', { name: /搜索/ }));

    expect((screen.getByRole('button', { name: /搜索/ }) as HTMLButtonElement).disabled).toBe(true);
    resolve(results);

    await waitFor(() => expect(screen.getByText('小明')).toBeTruthy());
    expect(mocks.searchUsers).toHaveBeenCalledWith('小');
    expect(screen.getByText('UID 5')).toBeTruthy();
    // userId 缺省时用 id 兜底
    expect(screen.getByText('UID 6')).toBeTruthy();
    expect(screen.getAllByRole('button', { name: /添加/ })).toHaveLength(2);
  });

  it('回车触发搜索，无结果时展示空态', async () => {
    mocks.searchUsers.mockResolvedValue([]);
    renderDialog();

    const input = screen.getByPlaceholderText('输入用户名或昵称');
    fireEvent.change(input, { target: { value: '无人' } });
    fireEvent.keyDown(input, { key: 'Enter' });

    await waitFor(() => expect(screen.getByText('没有找到匹配的用户。')).toBeTruthy());
    expect(mocks.searchUsers).toHaveBeenCalledWith('无人');
  });

  it('搜索失败提示并结束加载态', async () => {
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    mocks.searchUsers.mockRejectedValue(new Error('boom'));
    renderDialog();

    await search('小');

    await waitFor(() =>
      expect(mocks.toast).toHaveBeenCalledWith({
        title: '搜索失败',
        description: '无法搜索用户',
        variant: 'destructive',
      })
    );
    expect(errorSpy).toHaveBeenCalled();
    expect((screen.getByRole('button', { name: /搜索/ }) as HTMLButtonElement).disabled).toBe(false);
  });

  it('附加消息计数并随发送提交，成功后关闭并通知刷新', async () => {
    const { onOpenChange, onSent } = renderDialog();
    await search('小');
    await waitFor(() => expect(screen.getByText('小明')).toBeTruthy());

    fireEvent.change(screen.getByLabelText(/附加消息/), { target: { value: '一起练打字' } });
    expect(screen.getByText('5 / 200')).toBeTruthy();

    fireEvent.click(screen.getAllByRole('button', { name: /添加/ })[0]);

    await waitFor(() => expect(mocks.sendFriendRequest).toHaveBeenCalledWith(5, '一起练打字'));
    expect(mocks.toast).toHaveBeenCalledWith({ title: '好友请求已发送', description: '等待对方确认' });
    expect(onOpenChange).toHaveBeenCalledWith(false);
    expect(onSent).toHaveBeenCalledTimes(1);
  });

  it('重复申请提示已发送过请求', async () => {
    mocks.sendFriendRequest.mockRejectedValue(new Error('friend request already exist'));
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    renderDialog();
    await search('小');
    await waitFor(() => expect(screen.getByText('小明')).toBeTruthy());

    fireEvent.click(screen.getAllByRole('button', { name: /添加/ })[0]);

    await waitFor(() =>
      expect(mocks.toast).toHaveBeenCalledWith({ title: '已发送过请求', description: '请等待对方回应' })
    );
  });

  it('普通失败展示后端错误信息，非 Error 回退通用文案', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    const { rerender } = render(<AddFriendDialog open onOpenChange={vi.fn()} />);

    mocks.sendFriendRequest.mockRejectedValue(new Error('对方已满好友'));
    await search('小');
    await waitFor(() => expect(screen.getByText('小明')).toBeTruthy());
    fireEvent.click(screen.getAllByRole('button', { name: /添加/ })[0]);
    await waitFor(() =>
      expect(mocks.toast).toHaveBeenCalledWith({
        title: '发送失败',
        description: '对方已满好友',
        variant: 'destructive',
      })
    );

    rerender(<AddFriendDialog open onOpenChange={vi.fn()} />);
    mocks.sendFriendRequest.mockRejectedValue('network');
    await waitFor(() => expect(screen.getByText('小明')).toBeTruthy());
    fireEvent.click(screen.getAllByRole('button', { name: /添加/ })[0]);
    await waitFor(() =>
      expect(mocks.toast).toHaveBeenCalledWith({
        title: '发送失败',
        description: '无法发送好友请求',
        variant: 'destructive',
      })
    );
  });

  it('关闭时重置搜索关键词与结果', async () => {
    const onOpenChange = vi.fn();
    render(<AddFriendDialog open onOpenChange={onOpenChange} />);
    await search('小');
    await waitFor(() => expect(screen.getByText('小明')).toBeTruthy());

    // Radix 关闭按钮（sr-only Close）
    fireEvent.click(screen.getByRole('button', { name: 'Close' }));

    expect(onOpenChange).toHaveBeenCalledWith(false);
    expect((screen.getByPlaceholderText('输入用户名或昵称') as HTMLInputElement).value).toBe('');
    expect(screen.queryByText('小明')).toBeNull();
    expect(screen.getByText('输入关键词后回车搜索。')).toBeTruthy();
  });
});
