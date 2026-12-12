// @vitest-environment jsdom
/**
 * GroupDialogs 组件测试：建群表单与好友多选、群管理按角色显隐、公告/禁言/移出/邀请/退出解散流程。
 * 所有 IM 服务与好友列表均 mock，只验证前端编排与权限显隐，不触达网络。
 */
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const mocks = vi.hoisted(() => ({
  createGroup: vi.fn(),
  getMyGroups: vi.fn(),
  getGroupMembers: vi.fn(),
  inviteGroupMembers: vi.fn(),
  updateGroupAnnouncement: vi.fn(),
  setGroupMemberMute: vi.fn(),
  removeGroupMember: vi.fn(),
  quitGroup: vi.fn(),
  dismissGroup: vi.fn(),
  getFriendList: vi.fn(),
}));

vi.mock('@/services/im', () => ({
  createGroup: mocks.createGroup,
  getMyGroups: mocks.getMyGroups,
  getGroupMembers: mocks.getGroupMembers,
  inviteGroupMembers: mocks.inviteGroupMembers,
  updateGroupAnnouncement: mocks.updateGroupAnnouncement,
  setGroupMemberMute: mocks.setGroupMemberMute,
  removeGroupMember: mocks.removeGroupMember,
  quitGroup: mocks.quitGroup,
  dismissGroup: mocks.dismissGroup,
}));
vi.mock('@/services/friends', () => ({ getFriendList: mocks.getFriendList }));

import { CreateGroupDialog, GroupManageDialog } from './GroupDialogs';

const friends = [
  { userId: 2, username: '好友甲' },
  { userId: 3, username: '好友乙' },
];

const ownerGroup = { id: 3, name: '训练群', ownerId: 1, memberCount: 2, announcement: '旧公告' };
const ownerMembers = [
  { userId: 1, username: '我', role: 1, muted: false },
  { userId: 2, username: '好友甲', role: 2, muted: true },
];

beforeEach(() => {
  Object.values(mocks).forEach((mock) => mock.mockReset());
  mocks.getFriendList.mockResolvedValue(friends);
  mocks.getMyGroups.mockResolvedValue([ownerGroup]);
  mocks.getGroupMembers.mockResolvedValue(ownerMembers);
  vi.spyOn(window, 'confirm').mockReturnValue(true);
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

function renderCreate(onOpenChange = vi.fn(), onCreated = vi.fn()) {
  render(<CreateGroupDialog open onOpenChange={onOpenChange} onCreated={onCreated} />);
  return { onOpenChange, onCreated };
}

async function renderManage(selfId = 1, onChanged = vi.fn(), onLeft = vi.fn()) {
  render(
    <GroupManageDialog open groupId={3} selfId={selfId} onOpenChange={vi.fn()} onChanged={onChanged} onLeft={onLeft} />
  );
  await waitFor(() => expect(screen.queryByText('训练群', { exact: false })).toBeTruthy());
  return { onChanged, onLeft };
}

describe('features/im CreateGroupDialog', () => {
  it('加载好友并在名称非空后可创建', async () => {
    const { onOpenChange, onCreated } = renderCreate();
    await waitFor(() => expect(screen.getByText('好友甲')).toBeTruthy());

    const createButton = screen.getByRole('button', { name: '创建' }) as HTMLButtonElement;
    expect(createButton.disabled).toBe(true);

    fireEvent.change(screen.getByPlaceholderText('群名称（必填，≤50字）'), { target: { value: '新群' } });
    fireEvent.click(screen.getByRole('checkbox', { name: '好友甲' }));
    expect(createButton.disabled).toBe(false);

    mocks.createGroup.mockResolvedValueOnce({ id: 55, name: '新群' });
    await act(async () => {
      fireEvent.click(createButton);
    });

    expect(mocks.createGroup).toHaveBeenCalledWith('新群', [2]);
    expect(onOpenChange).toHaveBeenCalledWith(false);
    expect(onCreated).toHaveBeenCalledWith(55);
  });

  it('好友加载失败与空列表给出提示', async () => {
    mocks.getFriendList.mockRejectedValueOnce(new Error('offline'));
    renderCreate();
    await waitFor(() => expect(screen.getByText('无法加载好友列表')).toBeTruthy());
  });

  it('没有好友时展示空态', async () => {
    mocks.getFriendList.mockResolvedValueOnce([]);
    renderCreate();
    await waitFor(() => expect(screen.getByText('暂无好友可邀请')).toBeTruthy());
  });

  it('创建失败展示服务端错误并恢复按钮', async () => {
    const { onCreated } = renderCreate();
    await waitFor(() => expect(screen.getByText('好友甲')).toBeTruthy());
    fireEvent.change(screen.getByPlaceholderText('群名称（必填，≤50字）'), { target: { value: '新群' } });
    mocks.createGroup.mockRejectedValueOnce(new Error('群名已存在'));

    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: '创建' }));
    });
    expect(screen.getByText('群名已存在')).toBeTruthy();
    expect(onCreated).not.toHaveBeenCalled();
    expect((screen.getByRole('button', { name: '创建' }) as HTMLButtonElement).disabled).toBe(false);
  });
});

describe('features/im GroupManageDialog', () => {
  it('群主视图展示公告编辑、成员角色与邀请过滤', async () => {
    mocks.getFriendList.mockResolvedValueOnce([{ userId: 2, username: '已在群里' }]);
    await renderManage(1);

    expect(screen.getByText('群管理 · 训练群')).toBeTruthy();
    expect(screen.getByText('2 名成员 · 你是群主')).toBeTruthy();
    expect((screen.getByPlaceholderText('写下群公告（≤200字）') as HTMLTextAreaElement).value).toBe('旧公告');
    expect(screen.getByText('群主')).toBeTruthy();
    expect(screen.getByText('已禁言')).toBeTruthy();
    expect(screen.getByRole('button', { name: '解除禁言' })).toBeTruthy();
    expect(screen.getByRole('button', { name: '移出' })).toBeTruthy();
    await waitFor(() => expect(screen.getByText('没有可邀请的好友')).toBeTruthy());
  });

  it('普通成员只读公告且只能退出群聊', async () => {
    await renderManage(2);
    expect(screen.getByText('旧公告')).toBeTruthy();
    expect(screen.queryByPlaceholderText('写下群公告（≤200字）')).toBeNull();
    expect(screen.queryByRole('button', { name: '移出' })).toBeNull();
    expect(screen.getByRole('button', { name: '退出群聊' })).toBeTruthy();
  });

  it('群主保存公告后重新加载并通知父级', async () => {
    const { onChanged } = await renderManage(1);
    mocks.updateGroupAnnouncement.mockResolvedValueOnce(undefined);
    fireEvent.change(screen.getByPlaceholderText('写下群公告（≤200字）'), { target: { value: ' 新公告 ' } });

    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: '保存公告' }));
    });
    expect(mocks.updateGroupAnnouncement).toHaveBeenCalledWith(3, '新公告');
    expect(onChanged).toHaveBeenCalled();
    expect(mocks.getGroupMembers).toHaveBeenCalledTimes(2);
  });

  it('禁言与移出调用对应接口', async () => {
    const { onChanged } = await renderManage(1);
    mocks.setGroupMemberMute.mockResolvedValueOnce(undefined);
    mocks.removeGroupMember.mockResolvedValueOnce(undefined);

    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: '解除禁言' }));
    });
    expect(mocks.setGroupMemberMute).toHaveBeenCalledWith(3, 2, false);

    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: '移出' }));
    });
    expect(mocks.removeGroupMember).toHaveBeenCalledWith(3, 2);
    expect(onChanged).toHaveBeenCalledTimes(2);
  });

  it('勾选可邀请好友后提交并清空选择', async () => {
    mocks.getFriendList.mockResolvedValueOnce([{ userId: 9, username: '新朋友' }]);
    await renderManage(1);
    await waitFor(() => expect(screen.getByText('新朋友')).toBeTruthy());

    fireEvent.click(screen.getByRole('checkbox', { name: '新朋友' }));
    const inviteButton = screen.getByRole('button', { name: '邀请（1）' });
    mocks.inviteGroupMembers.mockResolvedValueOnce(undefined);

    await act(async () => {
      fireEvent.click(inviteButton);
    });
    expect(mocks.inviteGroupMembers).toHaveBeenCalledWith(3, [9]);
    expect(screen.getByRole('button', { name: '邀请（0）' })).toBeTruthy();
  });

  it('退出与解散需确认，确认后触发 onLeft，取消则不调用', async () => {
    const { onLeft } = await renderManage(1);
    mocks.dismissGroup.mockResolvedValueOnce(undefined);
    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: '解散群聊' }));
    });
    expect(window.confirm).toHaveBeenCalled();
    expect(mocks.dismissGroup).toHaveBeenCalledWith(3);
    expect(onLeft).toHaveBeenCalled();

    vi.mocked(window.confirm).mockReturnValueOnce(false);
    fireEvent.click(screen.getByRole('button', { name: '解散群聊' }));
    expect(mocks.dismissGroup).toHaveBeenCalledTimes(1);
  });

  it('群信息加载失败展示错误', async () => {
    mocks.getMyGroups.mockRejectedValueOnce(new Error('offline'));
    render(<GroupManageDialog open groupId={3} selfId={1} onOpenChange={vi.fn()} onChanged={vi.fn()} onLeft={vi.fn()} />);
    await waitFor(() => expect(screen.getByText('无法加载群信息')).toBeTruthy());
  });

  it('操作失败展示服务端消息', async () => {
    await renderManage(1);
    mocks.removeGroupMember.mockRejectedValueOnce(new Error('仅群主可操作'));
    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: '移出' }));
    });
    expect(screen.getByText('仅群主可操作')).toBeTruthy();
  });
});
