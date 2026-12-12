// @vitest-environment jsdom
/**
 * useChatSession 单测：单聊/群聊初始化、推送事件合并、发送与附件/语音、定位与群刷新。
 * 依赖的服务与长连接全部 mock，覆盖会话编排状态机而不触达真实网络。
 */
import { act, cleanup, renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const mocks = vi.hoisted(() => ({
  toast: vi.fn(),
  socketHandler: null as ((event: { type: string; [key: string]: unknown }) => void) | null,
  imStatus: 'open' as string,
  imSend: vi.fn(() => true),
  getProfile: vi.fn(),
  getMessagesByFriend: vi.fn(),
  getConversationMessagesBefore: vi.fn(),
  getAroundMessages: vi.fn(),
  getConversations: vi.fn(),
  markAsReadByFriend: vi.fn(),
  markConversationRead: vi.fn(),
  sendMessage: vi.fn(),
  sendGroupMessage: vi.fn(),
  uploadAttachment: vi.fn(),
  recallMessage: vi.fn(),
  getMyGroups: vi.fn(),
  getGroupMembers: vi.fn(),
}));

vi.mock('@/hooks/use-toast', () => ({ useToast: () => ({ toast: mocks.toast }) }));
vi.mock('@/hooks/use-im-socket', () => ({
  useImSocket: (handler: (event: { type: string }) => void) => {
    mocks.socketHandler = handler;
    return mocks.imStatus;
  },
}));
vi.mock('@/services/imSocket', () => ({ imSocket: { send: mocks.imSend } }));
vi.mock('@/services/user', () => ({ getProfile: mocks.getProfile }));
vi.mock('@/services/im', () => ({
  getProfile: mocks.getProfile,
  getMessagesByFriend: mocks.getMessagesByFriend,
  getConversationMessagesBefore: mocks.getConversationMessagesBefore,
  getAroundMessages: mocks.getAroundMessages,
  getConversations: mocks.getConversations,
  markAsReadByFriend: mocks.markAsReadByFriend,
  markConversationRead: mocks.markConversationRead,
  sendMessage: mocks.sendMessage,
  sendGroupMessage: mocks.sendGroupMessage,
  uploadAttachment: mocks.uploadAttachment,
  recallMessage: mocks.recallMessage,
  getMyGroups: mocks.getMyGroups,
  getGroupMembers: mocks.getGroupMembers,
}));

import { useChatSession } from './useChatSession';
import type { MessageDTO } from '@/types/database';

const user = { userId: 1, username: '我' };
const friendProfile = { userId: 2, username: '好友', nickname: null, avatar: '', role: 'user' };

function messageOf(patch: Partial<MessageDTO> = {}): MessageDTO {
  return {
    id: 10,
    senderId: 2,
    senderName: '好友',
    receiverId: 1,
    content: '你好',
    sendTime: '2026-12-12T00:00:00.000Z',
    isRead: false,
    type: 'text',
    ...patch,
  };
}

function resetMocks() {
  mocks.toast.mockReset();
  mocks.imSend.mockReset().mockReturnValue(true);
  mocks.imStatus = 'open';
  mocks.socketHandler = null;
  mocks.getProfile.mockReset().mockResolvedValue(friendProfile);
  mocks.getMessagesByFriend.mockReset().mockResolvedValue([]);
  mocks.getConversationMessagesBefore.mockReset().mockResolvedValue([]);
  mocks.getAroundMessages.mockReset().mockResolvedValue([]);
  mocks.getConversations.mockReset().mockResolvedValue([]);
  mocks.markAsReadByFriend.mockReset().mockResolvedValue(true);
  mocks.markConversationRead.mockReset().mockResolvedValue(true);
  mocks.sendMessage.mockReset();
  mocks.sendGroupMessage.mockReset();
  mocks.uploadAttachment.mockReset();
  mocks.recallMessage.mockReset().mockResolvedValue(messageOf());
  mocks.getMyGroups.mockReset().mockResolvedValue([]);
  mocks.getGroupMembers.mockReset().mockResolvedValue([]);
}

beforeEach(resetMocks);
afterEach(cleanup);

async function renderSingleChat() {
  const hook = renderHook(() => useChatSession(user, 2));
  await waitFor(() => expect(hook.result.current.loading).toBe(false));
  return hook;
}

describe('features/im useChatSession', () => {
  it('单聊初始化：拉好友资料、清未读与历史', async () => {
    const history = messageOf({ id: 3, content: '历史' });
    mocks.getMessagesByFriend.mockResolvedValueOnce([history]);

    const { result } = await renderSingleChat();

    expect(mocks.getProfile).toHaveBeenCalledWith(2);
    expect(mocks.markAsReadByFriend).toHaveBeenCalledWith(2);
    expect(mocks.getMessagesByFriend).toHaveBeenCalledWith(2, 0);
    expect(result.current.friend).toEqual(friendProfile);
    expect(result.current.messages.map((m) => m.id)).toEqual([3]);
    expect(result.current.isGroup).toBe(false);
  });

  it('群聊初始化：解析会话行主键并以行主键拉历史', async () => {
    mocks.getMyGroups.mockResolvedValueOnce([{ id: 3, name: '群', ownerId: 1, memberCount: 2 }]);
    mocks.getGroupMembers.mockResolvedValueOnce([{ userId: 4, username: '小明', role: 2, muted: false }]);
    mocks.getConversations.mockResolvedValueOnce([
      { conversationId: 55, conversationType: 2, groupId: 3 } as MessageDTO,
    ]);

    const { result } = renderHook(() => useChatSession(user, 0, 3));
    await waitFor(() => expect(result.current.loading).toBe(false));

    expect(mocks.markConversationRead).toHaveBeenCalledWith(55);
    expect(mocks.getConversationMessagesBefore).toHaveBeenCalledWith(55);
    expect(result.current.group).toMatchObject({ id: 3 });
    expect(result.current.members).toHaveLength(1);
    expect(result.current.isGroup).toBe(true);
  });

  it('收到会话内推送消息即合并并标记已读，非本会话消息忽略', async () => {
    const { result } = await renderSingleChat();
    mocks.markAsReadByFriend.mockClear();

    act(() => {
      mocks.socketHandler?.({ type: 'MESSAGE', message: messageOf({ id: 11, content: '新消息' }) });
    });
    expect(result.current.messages.some((m) => m.id === 11)).toBe(true);
    expect(mocks.markAsReadByFriend).toHaveBeenCalledWith(2);

    act(() => {
      mocks.socketHandler?.({
        type: 'MESSAGE',
        message: messageOf({ id: 12, senderId: 99, receiverId: 1 }),
      });
    });
    expect(result.current.messages.some((m) => m.id === 12)).toBe(false);
  });

  it('ACK/READ/RECALL 推送按 clientMsgId 更新本地消息', async () => {
    mocks.getMessagesByFriend.mockResolvedValueOnce([
      messageOf({ id: 5, senderId: 1, receiverId: 2, clientMsgId: 'c1', isRead: false }),
    ]);
    const { result } = await renderSingleChat();

    act(() => mocks.socketHandler?.({ type: 'ACK', clientMsgId: 'c1', id: 88, serverSeq: 3 }));
    expect(result.current.messages.find((m) => m.clientMsgId === 'c1')).toMatchObject({ id: 88, serverSeq: 3 });

    act(() => mocks.socketHandler?.({ type: 'READ', readerId: 2 }));
    expect(result.current.messages.find((m) => m.id === 88)?.isRead).toBe(true);

    act(() => mocks.socketHandler?.({ type: 'RECALL', clientMsgId: 'c1' }));
    expect(result.current.messages.find((m) => m.clientMsgId === 'c1')).toMatchObject({ recalled: true, content: '' });
  });

  it('对方输入状态 3 秒后自动消失', async () => {
    const { result } = await renderSingleChat();
    vi.useFakeTimers();
    try {
      act(() => mocks.socketHandler?.({ type: 'TYPING', userId: 2, typing: true }));
      expect(result.current.friendTyping).toBe(true);
      act(() => vi.advanceTimersByTime(3000));
      expect(result.current.friendTyping).toBe(false);
    } finally {
      vi.useRealTimers();
    }
  });

  it('发送失败推送：提示并移除对应乐观消息', async () => {
    mocks.getMessagesByFriend.mockResolvedValueOnce([messageOf({ id: -1, senderId: 1, clientMsgId: 'temp' })]);
    const { result } = await renderSingleChat();

    act(() => mocks.socketHandler?.({ type: 'ERROR', message: '网络异常', clientMsgId: 'temp' }));
    expect(mocks.toast).toHaveBeenCalledWith(expect.objectContaining({ title: '发送失败', variant: 'destructive' }));
    expect(result.current.messages.some((m) => m.clientMsgId === 'temp')).toBe(false);
  });

  it('WS 未连接时走 HTTP 发送，服务端消息回填并清空输入', async () => {
    mocks.imStatus = 'closed';
    const { result } = await renderSingleChat();
    mocks.sendMessage.mockResolvedValueOnce(messageOf({ id: 120, senderId: 1, receiverId: 2, content: 'hello' }));

    act(() => result.current.setInput('hello'));
    await act(async () => {
      await result.current.handleSend();
    });

    expect(mocks.sendMessage).toHaveBeenCalledWith(2, 'hello', 'text', expect.any(String), undefined);
    expect(result.current.input).toBe('');
    expect(result.current.sending).toBe(false);
    expect(result.current.messages.some((m) => m.id === 120)).toBe(true);
  });

  it('HTTP 发送失败恢复输入并提示', async () => {
    mocks.imStatus = 'closed';
    const { result } = await renderSingleChat();
    mocks.sendMessage.mockRejectedValueOnce(new Error('network'));
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);

    act(() => result.current.setInput('重试内容'));
    await act(async () => {
      await result.current.handleSend();
    });

    expect(result.current.input).toBe('重试内容');
    expect(mocks.toast).toHaveBeenCalledWith(expect.objectContaining({ title: '发送失败' }));
    errorSpy.mockRestore();
  });

  it('群聊发送解析 @成员并携带引用', async () => {
    mocks.imStatus = 'closed';
    mocks.getMyGroups.mockResolvedValueOnce([{ id: 3, name: '群', ownerId: 1, memberCount: 3 }]);
    mocks.getGroupMembers.mockResolvedValueOnce([
      { userId: 4, username: 'xiaoming', nickname: '小明', role: 2, muted: false },
    ]);
    mocks.getConversations.mockResolvedValueOnce([{ conversationId: 55, conversationType: 2, groupId: 3 } as MessageDTO]);
    mocks.sendGroupMessage.mockResolvedValueOnce(messageOf({ id: 130, senderId: 1, groupId: 3, content: '@小明 集合' }));

    const { result } = renderHook(() => useChatSession(user, 0, 3));
    await waitFor(() => expect(result.current.loading).toBe(false));

    act(() => {
      result.current.setQuoteTarget(messageOf({ id: 8, content: '原消息' }));
      result.current.setInput('@小明 集合');
    });
    await act(async () => {
      await result.current.handleSend();
    });

    expect(mocks.sendGroupMessage).toHaveBeenCalledWith(3, '@小明 集合', 'text', expect.any(String), {
      quoteMessageId: 8,
      mentionUserIds: [4],
      mentionAll: undefined,
    });
    expect(result.current.quoteTarget).toBeNull();
  });

  it('发送表情、图片与语音按类型投递', async () => {
    mocks.imStatus = 'closed';
    const { result } = await renderSingleChat();
    mocks.sendMessage.mockResolvedValue(messageOf({ id: 140, senderId: 1, receiverId: 2 }));

    await act(async () => {
      await result.current.handleSticker('🎉', 'emoji');
    });
    expect(mocks.sendMessage).toHaveBeenLastCalledWith(2, '🎉', 'emoji', expect.any(String), undefined);

    mocks.uploadAttachment.mockResolvedValueOnce({
      id: 61,
      originalName: 'a.png',
      mediaType: 'image/png',
      sizeBytes: 1024,
      kind: 5,
    });
    await act(async () => {
      await result.current.handleFile(new File(['x'], 'a.png', { type: 'image/png' }));
    });
    expect(mocks.uploadAttachment).toHaveBeenCalledWith(expect.any(File));
    expect(mocks.sendMessage).toHaveBeenLastCalledWith(2, '61', 'image', expect.any(String), undefined);

    mocks.uploadAttachment.mockResolvedValueOnce({
      id: 62,
      originalName: 'voice.webm',
      mediaType: 'audio/webm',
      sizeBytes: 2048,
      kind: 7,
    });
    await act(async () => {
      await result.current.handleVoice(new File(['x'], 'voice.webm', { type: 'audio/webm' }));
    });
    expect(mocks.uploadAttachment).toHaveBeenLastCalledWith(expect.any(File), 7);
    expect(mocks.sendMessage).toHaveBeenLastCalledWith(2, '62', 'voice', expect.any(String), undefined);
  });

  it('上传失败提示且不投递消息', async () => {
    mocks.imStatus = 'closed';
    const { result } = await renderSingleChat();
    mocks.uploadAttachment.mockRejectedValueOnce(new Error('文件过大'));

    await act(async () => {
      await result.current.handleFile(new File(['x'], 'a.txt'));
    });
    expect(mocks.toast).toHaveBeenCalledWith(
      expect.objectContaining({ title: '上传失败', description: '文件过大', variant: 'destructive' })
    );
    expect(mocks.sendMessage).not.toHaveBeenCalled();
  });

  it('撤回消息更新本地状态，失败提示', async () => {
    mocks.getMessagesByFriend.mockResolvedValueOnce([messageOf({ id: 70, senderId: 1, receiverId: 2, content: '待撤回' })]);
    const { result } = await renderSingleChat();

    await act(async () => {
      await result.current.handleRecall(result.current.messages[0]);
    });
    expect(mocks.recallMessage).toHaveBeenCalledWith(70);
    expect(result.current.messages[0]).toMatchObject({ recalled: true, content: '' });

    mocks.recallMessage.mockRejectedValueOnce(new Error('超过时限'));
    await act(async () => {
      await result.current.handleRecall(result.current.messages[0]);
    });
    expect(mocks.toast).toHaveBeenCalledWith(
      expect.objectContaining({ title: '撤回失败', description: '超过时限' })
    );
  });

  it('搜索定位懒解析会话行并合并上下文', async () => {
    const { result } = await renderSingleChat();
    mocks.getConversations.mockResolvedValueOnce([
      { conversationId: 77, conversationType: 1, senderId: 2 } as MessageDTO,
    ]);
    mocks.getAroundMessages.mockResolvedValueOnce([messageOf({ id: 500, content: '上下文' })]);

    let ok = false;
    await act(async () => {
      ok = await result.current.jumpToMessage(500);
    });
    expect(ok).toBe(true);
    expect(mocks.getAroundMessages).toHaveBeenCalledWith(77, 500);
    expect(result.current.messages.some((m) => m.id === 500)).toBe(true);
  });

  it('无会话行时定位返回 false', async () => {
    const { result } = await renderSingleChat();
    let ok = true;
    await act(async () => {
      ok = await result.current.jumpToMessage(1);
    });
    expect(ok).toBe(false);
    expect(mocks.getAroundMessages).not.toHaveBeenCalled();
  });

  it('群信息刷新后回填最新成员与群名', async () => {
    mocks.getMyGroups.mockResolvedValueOnce([{ id: 3, name: '旧群名', ownerId: 1, memberCount: 1 }]);
    mocks.getGroupMembers.mockResolvedValueOnce([]);
    mocks.getConversations.mockResolvedValueOnce([{ conversationId: 55, conversationType: 2, groupId: 3 } as MessageDTO]);
    const { result } = renderHook(() => useChatSession(user, 0, 3));
    await waitFor(() => expect(result.current.loading).toBe(false));

    mocks.getMyGroups.mockResolvedValueOnce([{ id: 3, name: '新群名', ownerId: 1, memberCount: 2 }]);
    mocks.getGroupMembers.mockResolvedValueOnce([{ userId: 8, username: '新成员', role: 2, muted: false }]);
    mocks.getConversations.mockResolvedValueOnce([{ conversationId: 56, conversationType: 2, groupId: 3 } as MessageDTO]);

    await act(async () => {
      await result.current.reloadGroup();
    });
    expect(result.current.group).toMatchObject({ name: '新群名' });
    expect(result.current.members).toHaveLength(1);
  });

  it('输入状态仅在单聊且连接打开时发送', async () => {
    const { result } = await renderSingleChat();
    act(() => result.current.notifyTyping('a'));
    expect(mocks.imSend).toHaveBeenCalledWith({ action: 'typing', receiverId: 2, typing: true });

    act(() => result.current.notifyTyping(''));
    expect(mocks.imSend).toHaveBeenLastCalledWith({ action: 'typing', receiverId: 2, typing: false });
  });

  it('未登录不加载任何会话数据', () => {
    renderHook(() => useChatSession(null, 2));
    expect(mocks.getProfile).not.toHaveBeenCalled();
    expect(mocks.getMessagesByFriend).not.toHaveBeenCalled();
  });

  it('群聊推送：群内他人消息合并并按会话行清未读，群外消息忽略', async () => {
    mocks.getMyGroups.mockResolvedValueOnce([{ id: 3, name: '群', ownerId: 1, memberCount: 2 }]);
    mocks.getGroupMembers.mockResolvedValueOnce([]);
    mocks.getConversations.mockResolvedValueOnce([
      { conversationId: 55, conversationType: 2, groupId: 3 } as MessageDTO,
    ]);
    const { result } = renderHook(() => useChatSession(user, 0, 3));
    await waitFor(() => expect(result.current.loading).toBe(false));
    mocks.markConversationRead.mockClear();

    act(() => {
      mocks.socketHandler?.({
        type: 'MESSAGE',
        message: messageOf({ id: 21, senderId: 4, receiverId: 0, groupId: 3 }),
      });
    });
    expect(result.current.messages.some((m) => m.id === 21)).toBe(true);
    expect(mocks.markConversationRead).toHaveBeenCalledWith(55);

    act(() => {
      mocks.socketHandler?.({
        type: 'MESSAGE',
        message: messageOf({ id: 22, senderId: 4, receiverId: 0, groupId: 9 }),
      });
    });
    expect(result.current.messages.some((m) => m.id === 22)).toBe(false);
  });

  it('群会话行缺失时跳过历史拉取', async () => {
    mocks.getMyGroups.mockResolvedValueOnce([{ id: 3, name: '群', ownerId: 1, memberCount: 1 }]);
    mocks.getGroupMembers.mockResolvedValueOnce([]);
    mocks.getConversations.mockResolvedValueOnce([]);

    const { result } = renderHook(() => useChatSession(user, 0, 3));
    await waitFor(() => expect(result.current.loading).toBe(false));

    expect(mocks.getConversationMessagesBefore).not.toHaveBeenCalled();
    expect(mocks.markConversationRead).not.toHaveBeenCalled();
  });

  it('群聊忽略已读与输入状态事件', async () => {
    mocks.getMyGroups.mockResolvedValueOnce([{ id: 3, name: '群', ownerId: 1, memberCount: 1 }]);
    mocks.getGroupMembers.mockResolvedValueOnce([]);
    mocks.getConversations.mockResolvedValueOnce([
      { conversationId: 55, conversationType: 2, groupId: 3 } as MessageDTO,
    ]);
    mocks.getConversationMessagesBefore.mockResolvedValueOnce([
      messageOf({ id: 31, senderId: 1, receiverId: 0, groupId: 3, isRead: false }),
    ]);

    const { result } = renderHook(() => useChatSession(user, 0, 3));
    await waitFor(() => expect(result.current.loading).toBe(false));

    act(() => mocks.socketHandler?.({ type: 'READ', readerId: 4 }));
    expect(result.current.messages.find((m) => m.id === 31)?.isRead).toBe(false);

    act(() => mocks.socketHandler?.({ type: 'TYPING', userId: 4, typing: true }));
    expect(result.current.friendTyping).toBe(false);
  });

  it('单聊初始化失败时结束 loading 并记录错误', async () => {
    mocks.getProfile.mockRejectedValueOnce(new Error('boom'));
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);

    const { result } = renderHook(() => useChatSession(user, 2));
    await waitFor(() => expect(result.current.loading).toBe(false));

    expect(result.current.friend).toBeNull();
    errorSpy.mockRestore();
  });

  it('空白输入不发送消息', async () => {
    const { result } = await renderSingleChat();
    act(() => result.current.setInput('   '));
    await act(async () => {
      await result.current.handleSend();
    });
    expect(mocks.sendMessage).not.toHaveBeenCalled();
  });

  it('WS 群聊发送携带 groupId 与提及参数', async () => {
    mocks.getMyGroups.mockResolvedValueOnce([{ id: 3, name: '群', ownerId: 1, memberCount: 2 }]);
    mocks.getGroupMembers.mockResolvedValueOnce([
      { userId: 4, username: 'xiaoming', nickname: '小明', role: 2, muted: false },
    ]);
    mocks.getConversations.mockResolvedValueOnce([
      { conversationId: 55, conversationType: 2, groupId: 3 } as MessageDTO,
    ]);
    const { result } = renderHook(() => useChatSession(user, 0, 3));
    await waitFor(() => expect(result.current.loading).toBe(false));

    act(() => result.current.setInput('@小明 集合'));
    await act(async () => {
      await result.current.handleSend();
    });

    expect(mocks.imSend).toHaveBeenCalledWith(
      expect.objectContaining({ action: 'chat', groupId: 3, mentionUserIds: [4] })
    );
  });

  it('断线或群聊下输入状态不发送', async () => {
    mocks.imStatus = 'closed';
    const single = await renderSingleChat();
    act(() => single.result.current.notifyTyping('a'));
    expect(mocks.imSend).not.toHaveBeenCalled();

    mocks.getMyGroups.mockResolvedValueOnce([{ id: 3, name: '群', ownerId: 1, memberCount: 1 }]);
    mocks.getGroupMembers.mockResolvedValueOnce([]);
    mocks.getConversations.mockResolvedValueOnce([]);
    const group = renderHook(() => useChatSession(user, 0, 3));
    await waitFor(() => expect(group.result.current.loading).toBe(false));
    act(() => group.result.current.notifyTyping('a'));
    expect(mocks.imSend).not.toHaveBeenCalled();
  });

  it('表情与语音发送失败提示', async () => {
    mocks.imStatus = 'closed';
    const { result } = await renderSingleChat();

    mocks.sendMessage.mockRejectedValueOnce(new Error('表情失败'));
    await act(async () => {
      await result.current.handleSticker('🎉');
    });
    expect(mocks.toast).toHaveBeenCalledWith(
      expect.objectContaining({ title: '发送失败', description: '表情失败', variant: 'destructive' })
    );

    mocks.uploadAttachment.mockRejectedValueOnce(new Error('语音失败'));
    await act(async () => {
      await result.current.handleVoice(new File(['x'], 'voice.webm', { type: 'audio/webm' }));
    });
    expect(mocks.toast).toHaveBeenCalledWith(
      expect.objectContaining({ title: '发送失败', description: '语音失败', variant: 'destructive' })
    );
  });

  it('单聊刷新群信息为空操作', async () => {
    const { result } = await renderSingleChat();
    mocks.getMyGroups.mockClear();

    await act(async () => {
      await result.current.reloadGroup();
    });

    expect(mocks.getMyGroups).not.toHaveBeenCalled();
    expect(mocks.getGroupMembers).not.toHaveBeenCalled();
  });

  it('群聊定位懒解析群会话行', async () => {
    mocks.getMyGroups.mockResolvedValueOnce([{ id: 3, name: '群', ownerId: 1, memberCount: 1 }]);
    mocks.getGroupMembers.mockResolvedValueOnce([]);
    mocks.getConversations.mockResolvedValueOnce([]);
    const { result } = renderHook(() => useChatSession(user, 0, 3));
    await waitFor(() => expect(result.current.loading).toBe(false));

    mocks.getConversations.mockResolvedValueOnce([
      { conversationId: 88, conversationType: 2, groupId: 3 } as MessageDTO,
    ]);
    mocks.getAroundMessages.mockResolvedValueOnce([messageOf({ id: 900, groupId: 3, receiverId: 0 })]);

    let ok = false;
    await act(async () => {
      ok = await result.current.jumpToMessage(900);
    });

    expect(ok).toBe(true);
    expect(mocks.getAroundMessages).toHaveBeenCalledWith(88, 900);
  });

  it('群聊初始化失败时结束 loading', async () => {
    mocks.getMyGroups.mockRejectedValueOnce(new Error('boom'));
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);

    const { result } = renderHook(() => useChatSession(user, 0, 3));
    await waitFor(() => expect(result.current.loading).toBe(false));

    expect(result.current.group).toBeNull();
    errorSpy.mockRestore();
  });

  it('输入状态 2 秒后自动发送结束帧', async () => {
    const { result } = await renderSingleChat();
    vi.useFakeTimers();
    try {
      act(() => result.current.notifyTyping('a'));
      expect(mocks.imSend).toHaveBeenCalledWith({ action: 'typing', receiverId: 2, typing: true });

      act(() => vi.advanceTimersByTime(2000));
      expect(mocks.imSend).toHaveBeenLastCalledWith({ action: 'typing', receiverId: 2, typing: false });
    } finally {
      vi.useRealTimers();
    }
  });

  it('定位接口失败返回 false', async () => {
    const { result } = await renderSingleChat();
    mocks.getConversations.mockRejectedValueOnce(new Error('boom'));
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);

    let ok = true;
    await act(async () => {
      ok = await result.current.jumpToMessage(1);
    });

    expect(ok).toBe(false);
    errorSpy.mockRestore();
  });

  it('群信息刷新失败保持原状态', async () => {
    mocks.getMyGroups.mockResolvedValueOnce([{ id: 3, name: '原群名', ownerId: 1, memberCount: 1 }]);
    mocks.getGroupMembers.mockResolvedValueOnce([]);
    mocks.getConversations.mockResolvedValueOnce([]);
    const { result } = renderHook(() => useChatSession(user, 0, 3));
    await waitFor(() => expect(result.current.loading).toBe(false));
    mocks.getMyGroups.mockRejectedValueOnce(new Error('boom'));
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);

    await act(async () => {
      await result.current.reloadGroup();
    });

    expect(result.current.group).toMatchObject({ name: '原群名' });
    errorSpy.mockRestore();
  });

  it('撤回按 clientMsgId 命中本地消息', async () => {
    mocks.getMessagesByFriend.mockResolvedValueOnce([
      messageOf({ id: 70, senderId: 1, receiverId: 2, content: '待撤回', clientMsgId: 'c70' }),
      messageOf({ id: 71, senderId: 1, receiverId: 2, content: '保留', clientMsgId: 'c71' }),
    ]);
    const { result } = await renderSingleChat();

    await act(async () => {
      await result.current.handleRecall({ ...result.current.messages[0], id: 999 });
    });

    expect(mocks.recallMessage).toHaveBeenCalledWith(999);
    expect(result.current.messages[0]).toMatchObject({ recalled: true, content: '' });
    expect(result.current.messages[1]).toMatchObject({ content: '保留' });
  });
});
