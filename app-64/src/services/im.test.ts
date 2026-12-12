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

// 锁死上传超时常量，避免测试依赖真实值，仅验证透传逻辑
vi.mock('@/db/client', () => ({ apiClient: api, LONG_REQUEST_TIMEOUT_MS: 60000 }));

import {
  addSticker,
  createGroup,
  dismissGroup,
  downloadAttachment,
  forwardMessage,
  getAroundMessages,
  getConversationMessages,
  getConversationMessagesBefore,
  getConversations,
  getGroupMembers,
  getMessagesByFriend,
  getMyGroups,
  getStickers,
  getSystemMessages,
  getUnreadCount,
  inviteGroupMembers,
  markAllSystemMessagesAsRead,
  markAsReadByFriend,
  markConversationRead,
  markMessageAsRead,
  markNotificationAsRead,
  quitGroup,
  recallMessage,
  removeGroupMember,
  removeSticker,
  reorderStickers,
  searchMessages,
  sendGroupMessage,
  sendMessage,
  setConversationMute,
  setGroupMemberMute,
  updateGroupAnnouncement,
  uploadAttachment,
} from './im';

beforeEach(() => {
  Object.values(api).forEach((method) => method.mockReset());
  api.get.mockResolvedValue({ data: { data: undefined } });
  api.post.mockResolvedValue({ data: { data: undefined } });
  api.put.mockResolvedValue({ data: { data: undefined } });
  api.patch.mockResolvedValue({ data: { data: undefined } });
  api.delete.mockResolvedValue({ data: { data: undefined } });
});

describe('services/im 会话与消息读取', () => {
  it('会话列表缺省返回空数组', async () => {
    expect(await getConversations()).toEqual([]);
    expect(api.get).toHaveBeenCalledWith('/messages/conversations');
  });

  it('会话分页消息默认 page=0/size=20', async () => {
    await getConversationMessages(9);
    expect(api.get).toHaveBeenCalledWith('/messages/conversation/9', {
      params: { page: 0, size: 20 },
    });

    await getConversationMessages(9, 2, 50);
    expect(api.get).toHaveBeenLastCalledWith('/messages/conversation/9', {
      params: { page: 2, size: 50 },
    });
  });

  it('好友消息 beforeId 存在时走游标参数，否则走 offset', async () => {
    await getMessagesByFriend(3);
    expect(api.get).toHaveBeenLastCalledWith('/messages', {
      params: { friendId: 3, offset: 0 },
    });

    await getMessagesByFriend(3, 40, 100);
    expect(api.get).toHaveBeenLastCalledWith('/messages', {
      params: { friendId: 3, beforeId: 100, limit: 20 },
    });
  });

  it('会话游标历史默认每页 20', async () => {
    await getConversationMessagesBefore(9);
    expect(api.get).toHaveBeenCalledWith('/messages/conversation/9/before', {
      params: { beforeId: undefined, limit: 20 },
    });
  });

  it('全局搜索与上下文定位携带各自参数', async () => {
    await searchMessages('关键字');
    expect(api.get).toHaveBeenLastCalledWith('/messages/search', {
      params: { keyword: '关键字', limit: 50 },
    });

    await getAroundMessages(9, 77);
    expect(api.get).toHaveBeenLastCalledWith('/messages/conversation/9/around', {
      params: { messageId: 77, before: 10, after: 10 },
    });
  });
});

describe('services/im 会话已读与免打扰', () => {
  it('整会话已读与免打扰返回后端布尔结果', async () => {
    api.post.mockResolvedValueOnce({ data: { data: true } });
    api.patch.mockResolvedValueOnce({ data: { data: false } });

    expect(await markConversationRead(9)).toBe(true);
    expect(api.post).toHaveBeenCalledWith('/messages/conversation/9/read');

    expect(await setConversationMute(9, false)).toBe(false);
    expect(api.patch).toHaveBeenCalledWith('/messages/conversation/9/mute', { mute: false });
  });

  it('转发消息同时透传目标用户与目标群', async () => {
    api.post.mockResolvedValueOnce({ data: { data: { id: 1 } } });

    expect(await forwardMessage(5, 3, 8)).toEqual({ id: 1 });
    expect(api.post).toHaveBeenCalledWith('/messages/forward', {
      messageId: 5,
      targetUserId: 3,
      targetGroupId: 8,
    });
  });
});

describe('services/im 表情包', () => {
  it('表情包 CRUD 与排序', async () => {
    api.get.mockResolvedValueOnce({ data: { data: [{ id: 1 }] } });
    api.post.mockResolvedValueOnce({ data: { data: { id: 2 } } });
    api.delete.mockResolvedValueOnce({ data: { data: true } });
    api.put.mockResolvedValueOnce({ data: { data: true } });

    expect(await getStickers()).toEqual([{ id: 1 }]);
    expect(await addSticker(30)).toEqual({ id: 2 });
    expect(api.post).toHaveBeenCalledWith('/stickers/30');
    expect(await removeSticker(2)).toBe(true);
    expect(api.delete).toHaveBeenCalledWith('/stickers/2');
    expect(await reorderStickers([2, 1])).toBe(true);
    expect(api.put).toHaveBeenCalledWith('/stickers/order', [2, 1]);
  });
});

describe('services/im 发送消息', () => {
  it('单聊发送透传可选项', async () => {
    api.post.mockResolvedValueOnce({ data: { data: { id: 1 } } });

    expect(await sendMessage(3, '你好', 'text', 'cid-1', 9)).toEqual({ id: 1 });
    expect(api.post).toHaveBeenCalledWith('/messages', {
      receiverId: 3,
      content: '你好',
      type: 'text',
      clientMsgId: 'cid-1',
      quoteMessageId: 9,
    });
  });

  it('群聊发送合并 @ 与引用选项', async () => {
    api.post.mockResolvedValueOnce({ data: { data: { id: 2 } } });

    await sendGroupMessage(8, 'hi', 'text', 'cid-2', {
      quoteMessageId: 1,
      mentionUserIds: [3, 4],
      mentionAll: true,
    });

    expect(api.post).toHaveBeenCalledWith('/messages', {
      groupId: 8,
      content: 'hi',
      type: 'text',
      clientMsgId: 'cid-2',
      quoteMessageId: 1,
      mentionUserIds: [3, 4],
      mentionAll: true,
    });
  });

  it('群聊无选项时各可选字段为 undefined', async () => {
    await sendGroupMessage(8, 'hi');

    expect(api.post).toHaveBeenCalledWith('/messages', {
      groupId: 8,
      content: 'hi',
      type: 'text',
      clientMsgId: undefined,
      quoteMessageId: undefined,
      mentionUserIds: undefined,
      mentionAll: undefined,
    });
  });
});

describe('services/im 群管理', () => {
  it('创建群、我的群与成员列表', async () => {
    api.post.mockResolvedValueOnce({ data: { data: { id: 1 } } });
    api.get.mockResolvedValueOnce({ data: { data: [{ id: 1 }] } });
    api.get.mockResolvedValueOnce({ data: { data: [{ userId: 2 }] } });

    expect(await createGroup('群', [1, 2])).toEqual({ id: 1 });
    expect(api.post).toHaveBeenCalledWith('/groups', { name: '群', memberIds: [1, 2] });
    expect(await getMyGroups()).toEqual([{ id: 1 }]);
    expect(api.get).toHaveBeenNthCalledWith(1, '/groups/my');
    expect(await getGroupMembers(1)).toEqual([{ userId: 2 }]);
    expect(api.get).toHaveBeenNthCalledWith(2, '/groups/1/members');
  });

  it('邀请成员字段名对齐后端 memberIds', async () => {
    api.post.mockResolvedValueOnce({ data: { data: { id: 1 } } });

    await inviteGroupMembers(1, [5, 6]);
    expect(api.post).toHaveBeenCalledWith('/groups/1/members', { memberIds: [5, 6] });
  });

  it('移除成员、退群、解散与公告更新', async () => {
    api.delete.mockResolvedValueOnce({ data: { data: true } });
    api.post.mockResolvedValueOnce({ data: { data: true } });
    api.delete.mockResolvedValueOnce({ data: { data: true } });
    api.put.mockResolvedValueOnce({ data: { data: { id: 1, announcement: 'a' } } });

    expect(await removeGroupMember(1, 5)).toBe(true);
    expect(api.delete).toHaveBeenNthCalledWith(1, '/groups/1/members/5');
    expect(await quitGroup(1)).toBe(true);
    expect(api.post).toHaveBeenCalledWith('/groups/1/quit');
    expect(await dismissGroup(1)).toBe(true);
    expect(api.delete).toHaveBeenNthCalledWith(2, '/groups/1');
    expect(await updateGroupAnnouncement(1, 'a')).toEqual({ id: 1, announcement: 'a' });
    expect(api.put).toHaveBeenCalledWith('/groups/1/announcement', { announcement: 'a' });
  });

  it('成员禁言默认开启', async () => {
    api.patch.mockResolvedValueOnce({ data: { data: true } });

    expect(await setGroupMemberMute(1, 5)).toBe(true);
    expect(api.patch).toHaveBeenCalledWith('/groups/1/members/5/mute', { muted: true });

    await setGroupMemberMute(1, 5, false);
    expect(api.patch).toHaveBeenLastCalledWith('/groups/1/members/5/mute', { muted: false });
  });
});

describe('services/im 附件', () => {
  it('上传附件使用 FormData 与长超时，kind 可选', async () => {
    api.post.mockResolvedValueOnce({
      data: { data: { id: 7, originalName: 'a.png', mediaType: 'image/png', sizeBytes: 1, kind: 8 } },
    });
    const file = new File(['x'], 'a.png', { type: 'image/png' });

    const created = await uploadAttachment(file, 8);

    expect(created.id).toBe(7);
    const [url, body, config] = api.post.mock.calls[0];
    expect(url).toBe('/messages/attachments');
    expect(body).toBeInstanceOf(FormData);
    expect((body as FormData).get('file')).toBe(file);
    expect(config).toEqual({
      headers: { 'Content-Type': 'multipart/form-data' },
      params: { kind: 8 },
      timeout: 60000,
    });

    await uploadAttachment(file);
    expect(api.post.mock.calls[1][2].params).toBeUndefined();
  });

  it('下载附件按 blob 返回并透传响应体', async () => {
    const blob = new Blob(['data']);
    api.get.mockResolvedValueOnce({ data: blob });

    expect(await downloadAttachment(7)).toBe(blob);
    expect(api.get).toHaveBeenCalledWith('/messages/attachments/7', { responseType: 'blob' });
  });
});

describe('services/im 撤回与已读通知', () => {
  it('撤回、单条已读与通知已读', async () => {
    api.post.mockResolvedValueOnce({ data: { data: { id: 5, recalled: true } } });
    api.patch.mockResolvedValueOnce({ data: { data: true } });
    api.patch.mockResolvedValueOnce({ data: { data: true } });

    expect(await recallMessage(5)).toEqual({ id: 5, recalled: true });
    expect(api.post).toHaveBeenCalledWith('/messages/5/recall');
    expect(await markMessageAsRead(5)).toBe(true);
    expect(api.patch).toHaveBeenNthCalledWith(1, '/messages/5/read');
    expect(await markNotificationAsRead(9)).toBe(true);
    expect(api.patch).toHaveBeenNthCalledWith(2, '/messages/notifications/9/read');
  });

  it('系统消息全部已读缺省 0', async () => {
    expect(await markAllSystemMessagesAsRead()).toBe(0);
    expect(api.post).toHaveBeenCalledWith('/messages/system/read-all');

    api.post.mockResolvedValueOnce({ data: { data: 12 } });
    expect(await markAllSystemMessagesAsRead()).toBe(12);
  });

  it('按好友置读、未读数与系统消息', async () => {
    api.post.mockResolvedValueOnce({ data: { data: true } });
    api.get.mockResolvedValueOnce({ data: { data: 4 } });
    api.get.mockResolvedValueOnce({ data: { data: [{ id: 1 }] } });

    expect(await markAsReadByFriend(3)).toBe(true);
    expect(api.post).toHaveBeenCalledWith('/messages/read-by-friend', null, {
      params: { friendId: 3 },
    });
    expect(await getUnreadCount()).toBe(4);
    expect(api.get).toHaveBeenNthCalledWith(1, '/messages/unread-count');
    expect(await getSystemMessages()).toEqual([{ id: 1 }]);
    expect(api.get).toHaveBeenNthCalledWith(2, '/messages/system');
  });
});
