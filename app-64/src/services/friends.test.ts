import { beforeEach, describe, expect, it, vi } from 'vitest';

const { api } = vi.hoisted(() => ({
  api: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    patch: vi.fn(),
    delete: vi.fn(),
  },
}));

vi.mock('@/db/client', () => ({ apiClient: api }));

import {
  blockFriend,
  deleteFriend,
  getBlockedFriends,
  getFriendList,
  getFriendRequests,
  handleFriendRequest,
  searchUsers,
  sendFriendRequest,
  unblockFriend,
} from './friends';

beforeEach(() => {
  Object.values(api).forEach((method) => method.mockReset());
  api.get.mockResolvedValue({ data: { data: undefined } });
  api.post.mockResolvedValue({ data: { data: undefined } });
  api.patch.mockResolvedValue({ data: { data: undefined } });
  api.delete.mockResolvedValue({ data: { data: undefined } });
});

describe('services/friends 好友列表', () => {
  it('好友列表空数据返回空数组', async () => {
    expect(await getFriendList()).toEqual([]);
    expect(api.get).toHaveBeenCalledWith('/friends');
  });

  it('好友列表透传数据', async () => {
    api.get.mockResolvedValueOnce({ data: { data: [{ friendId: 2 }] } });

    expect(await getFriendList()).toEqual([{ friendId: 2 }]);
  });

  it('搜索用户携带关键词并兜底空数组', async () => {
    expect(await searchUsers('小明')).toEqual([]);
    expect(api.get).toHaveBeenCalledWith('/friends/search', { params: { keyword: '小明' } });
  });

  it('拉黑列表空数据返回空数组', async () => {
    expect(await getBlockedFriends()).toEqual([]);
    expect(api.get).toHaveBeenCalledWith('/friends/blocked');
  });
});

describe('services/friends 申请', () => {
  it('发送申请时去除首尾空格', async () => {
    api.post.mockResolvedValueOnce({ data: { data: { id: 11 } } });

    expect(await sendFriendRequest(2, '  你好  ')).toEqual({ id: 11 });
    expect(api.post).toHaveBeenCalledWith('/friends/request', null, {
      params: { receiverId: 2, applyMessage: '你好' },
    });
  });

  it('空白申请语转为 undefined', async () => {
    await sendFriendRequest(2, '   ');
    expect(api.post).toHaveBeenLastCalledWith('/friends/request', null, {
      params: { receiverId: 2, applyMessage: undefined },
    });

    await sendFriendRequest(3);
    expect(api.post).toHaveBeenLastCalledWith('/friends/request', null, {
      params: { receiverId: 3, applyMessage: undefined },
    });
  });

  it('处理申请走 PATCH 并返回布尔', async () => {
    api.patch.mockResolvedValueOnce({ data: { data: true } });

    expect(await handleFriendRequest(11, 'accepted')).toBe(true);
    expect(api.patch).toHaveBeenCalledWith('/friends/request/11', null, {
      params: { status: 'accepted' },
    });
  });

  it('申请列表空数据返回空数组', async () => {
    expect(await getFriendRequests()).toEqual([]);
    expect(api.get).toHaveBeenCalledWith('/friends/request');
  });
});

describe('services/friends 关系维护', () => {
  it('删除好友', async () => {
    api.delete.mockResolvedValueOnce({ data: { data: true } });

    expect(await deleteFriend(2)).toBe(true);
    expect(api.delete).toHaveBeenCalledWith('/friends/2');
  });

  it('拉黑与取消拉黑', async () => {
    api.post.mockResolvedValueOnce({ data: { data: true } });
    expect(await blockFriend(2)).toBe(true);
    expect(api.post).toHaveBeenCalledWith('/friends/2/block');

    api.delete.mockResolvedValueOnce({ data: { data: true } });
    expect(await unblockFriend(2)).toBe(true);
    expect(api.delete).toHaveBeenCalledWith('/friends/2/block');
  });
});
