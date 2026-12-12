// @vitest-environment jsdom
/**
 * ChatThread 组件测试：加载/未找到/单聊/群聊四态、连接状态条、禁言只读、消息锚点定位与高亮、
 * 文件保存失败提示、转发与群管理对话框接线。会话编排 hook 与子组件全部替身化，
 * 只验证本组件的路由参数、页面级状态与回调装配。
 */
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { GroupMemberDTO, MessageDTO } from '@/types/database';

const session = vi.hoisted(() => ({ state: {} as Record<string, unknown> }));

vi.mock('@/contexts/AuthContext', () => ({
  useAuth: () => ({ user: { userId: 1, username: '我' } }),
}));
vi.mock('./useChatSession', () => ({ useChatSession: () => session.state }));
vi.mock('./ChatMessageList', () => ({
  ChatMessageList: (props: {
    messages: MessageDTO[];
    highlightId: number;
    onSaveFile: (message: { content: string; attachmentName?: string }) => void;
    onForward: (message: MessageDTO) => void;
  }) => (
    <div data-testid="message-list" data-highlight={String(props.highlightId)}>
      {props.messages.map((m) => (
        <div key={m.id} data-mid={m.id}>
          消息{m.id}
        </div>
      ))}
      <button type="button" onClick={() => props.onSaveFile({ content: 'att-1', attachmentName: '附件.txt' })}>
        保存附件
      </button>
      <button type="button" onClick={() => props.onSaveFile({ content: 'att-2' })}>
        保存无名字附件
      </button>
      <button type="button" onClick={() => props.onForward({ id: 3, content: '待转发' } as MessageDTO)}>
        触发转发
      </button>
    </div>
  ),
}));
vi.mock('./ChatComposer', () => ({
  ChatComposer: (props: { iAmMuted: boolean; isGroup: boolean }) => (
    <div data-testid="composer" data-muted={String(props.iAmMuted)} data-group={String(props.isGroup)} />
  ),
}));
vi.mock('./ForwardDialog', () => ({
  ForwardDialog: (props: {
    message: MessageDTO | null;
    open: boolean;
    onOpenChange: (v: boolean) => void;
    onForwarded: () => void;
  }) => (
    <div data-testid="forward-dialog" data-open={String(props.open)} data-message={props.message?.id ?? ''}>
      <button type="button" onClick={props.onForwarded}>
        模拟转发成功
      </button>
      <button type="button" onClick={() => props.onOpenChange(false)}>
        关闭转发
      </button>
    </div>
  ),
}));
vi.mock('./GroupDialogs', () => ({
  GroupManageDialog: (props: {
    open: boolean;
    onOpenChange: (v: boolean) => void;
    onChanged: () => void;
    onLeft: () => void;
  }) => (
    <div data-testid="group-manage" data-open={String(props.open)}>
      <button type="button" onClick={props.onChanged}>
        刷新群资料
      </button>
      <button type="button" onClick={props.onLeft}>
        退出群聊
      </button>
      <button type="button" onClick={() => props.onOpenChange(false)}>
        关闭群管理
      </button>
    </div>
  ),
}));
const download = vi.hoisted(() => ({ mock: vi.fn() }));
vi.mock('./attachmentBlob', () => ({ downloadAttachmentAsFile: download.mock }));

import { ChatThread } from './ChatThread';

function baseSession(patch: Record<string, unknown> = {}): Record<string, unknown> {
  return {
    friend: { userId: 2, username: '好友甲' },
    group: null,
    members: [],
    isGroup: false,
    messages: [],
    input: '',
    setInput: vi.fn(),
    loading: false,
    sending: false,
    friendTyping: false,
    imStatus: 'open',
    notifyTyping: vi.fn(),
    handleSend: vi.fn(),
    handleSticker: vi.fn(),
    handleVoice: vi.fn(),
    handleFile: vi.fn(),
    handleRecall: vi.fn(),
    quoteTarget: null,
    setQuoteTarget: vi.fn(),
    jumpToMessage: vi.fn().mockResolvedValue(true),
    reloadGroup: vi.fn(),
    toast: vi.fn(),
    ...patch,
  };
}

function LocationProbe() {
  const location = useLocation();
  return <div data-testid="location">{`${location.pathname}${location.search}`}</div>;
}

function renderThread(friendId: number, groupId: number, initialEntry = '/apps/social/chat/2') {
  render(
    <MemoryRouter initialEntries={[initialEntry]}>
      <Routes>
        <Route path="/apps/social/chat/:friendId" element={<ChatThread friendId={friendId} groupId={groupId} />} />
        <Route path="/apps/social/chat/group/:groupId" element={<ChatThread friendId={0} groupId={3} />} />
        <Route path="/apps/social/messages" element={<div>消息中心页面</div>} />
        <Route path="/apps/social/friends" element={<div>好友列表页面</div>} />
      </Routes>
      <LocationProbe />
    </MemoryRouter>
  );
}

const groupMembers: GroupMemberDTO[] = [
  { userId: 1, username: '我', role: 1, muted: true },
  { userId: 2, username: '好友甲', role: 2, muted: false },
];

beforeEach(() => {
  session.state = baseSession();
  download.mock.mockReset();
  download.mock.mockResolvedValue(undefined);
  // jsdom 未实现 scrollIntoView，锚点高亮效果会调用它
  Element.prototype.scrollIntoView = vi.fn();
});

afterEach(() => {
  cleanup();
  vi.useRealTimers();
});

describe('features/im ChatThread', () => {
  it('有合法 id 且加载中时只展示加载态', () => {
    session.state = baseSession({ loading: true });
    renderThread(2, 0);

    expect(screen.getByText('加载中 · LOADING')).toBeTruthy();
    expect(screen.queryByTestId('message-list')).toBeNull();
  });

  it('路由参数缺失时直接落到未找到分支', () => {
    session.state = baseSession({ loading: true, friend: null });
    renderThread(0, 0);

    expect(screen.queryByText('加载中 · LOADING')).toBeNull();
    expect(screen.getByText('未找到该用户。')).toBeTruthy();
  });

  it('单聊未找到好友时展示说明并可返回消息中心', () => {
    session.state = baseSession({ friend: null });
    renderThread(2, 0);

    expect(screen.getByText('这位用户可能已经不存在，或已被移除好友。')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: /返回消息中心/ }));
    expect(screen.getByText('消息中心页面')).toBeTruthy();
  });

  it('群聊未找到群组时展示解散提示', () => {
    session.state = baseSession({ isGroup: true, group: null, friend: null });
    renderThread(0, 3, '/apps/social/chat/group/3');

    expect(screen.getByText('未找到该群组。')).toBeTruthy();
    expect(screen.getByText('该群组可能已被解散，或你已不在群中。')).toBeTruthy();
  });

  it('单聊展示好友名、连接状态、消息计数与正在输入', () => {
    session.state = baseSession({
      friend: { userId: 2, username: '好友甲' },
      friendTyping: true,
      messages: [
        { id: 1, content: '一' },
        { id: 2, content: '二' },
      ],
      imStatus: 'closed',
    });
    renderThread(2, 0);

    expect(screen.getByRole('heading', { name: '好友甲' })).toBeTruthy();
    expect(screen.getByText('连接断开，轮询中')).toBeTruthy();
    expect(screen.getByText('正在输入…')).toBeTruthy();
    expect(screen.getByText('共 2 条')).toBeTruthy();
    expect(screen.getByTestId('composer').getAttribute('data-group')).toBe('false');
    expect(screen.getByTestId('composer').getAttribute('data-muted')).toBe('false');

    fireEvent.click(screen.getByRole('button', { name: '好友列表' }));
    expect(screen.getByText('好友列表页面')).toBeTruthy();
  });

  it('群聊展示群名与成员数，禁言成员只读，群管理可开合并刷新/退出', () => {
    session.state = baseSession({
      isGroup: true,
      friend: null,
      group: { id: 3, name: '训练群', ownerId: 1, memberCount: 2 },
      members: groupMembers,
      imStatus: 'open',
    });
    renderThread(0, 3, '/apps/social/chat/group/3');

    expect(screen.getByRole('heading', { name: '训练群' })).toBeTruthy();
    expect(screen.getByText('2 名成员 · 实时连接')).toBeTruthy();
    expect(screen.getByTestId('composer').getAttribute('data-muted')).toBe('true');
    expect(screen.getByTestId('group-manage').getAttribute('data-open')).toBe('false');

    fireEvent.click(screen.getByRole('button', { name: '群管理' }));
    expect(screen.getByTestId('group-manage').getAttribute('data-open')).toBe('true');

    fireEvent.click(screen.getByRole('button', { name: '刷新群资料' }));
    expect(session.state.reloadGroup).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole('button', { name: '退出群聊' }));
    expect(screen.getByText('消息中心页面')).toBeTruthy();
  });

  it('转发消息后提示成功，关闭对话框清空目标', async () => {
    session.state = baseSession({ messages: [{ id: 3, content: '待转发' }] });
    renderThread(2, 0);

    fireEvent.click(screen.getByRole('button', { name: '触发转发' }));
    expect(screen.getByTestId('forward-dialog').getAttribute('data-open')).toBe('true');
    expect(screen.getByTestId('forward-dialog').getAttribute('data-message')).toBe('3');

    fireEvent.click(screen.getByRole('button', { name: '模拟转发成功' }));
    expect(session.state.toast).toHaveBeenCalledWith({ title: '转发成功' });

    fireEvent.click(screen.getByRole('button', { name: '关闭转发' }));
    expect(screen.getByTestId('forward-dialog').getAttribute('data-open')).toBe('false');
  });

  it('保存附件传附件名，缺省时回退 file', async () => {
    renderThread(2, 0);

    fireEvent.click(screen.getByRole('button', { name: '保存附件' }));
    fireEvent.click(screen.getByRole('button', { name: '保存无名字附件' }));

    await waitFor(() => expect(download.mock).toHaveBeenCalledTimes(2));
    expect(download.mock).toHaveBeenNthCalledWith(1, 'att-1', '附件.txt');
    expect(download.mock).toHaveBeenNthCalledWith(2, 'att-2', 'file');
  });

  it('下载失败时提示不可下载', async () => {
    download.mock.mockRejectedValue(new Error('boom'));
    renderThread(2, 0);

    fireEvent.click(screen.getByRole('button', { name: '保存附件' }));

    await waitFor(() =>
      expect(session.state.toast).toHaveBeenCalledWith({
        title: '下载失败',
        description: '无法下载文件',
        variant: 'destructive',
      })
    );
  });

  it('?msg= 锚点定位成功后滚动高亮并在 3 秒后取消', async () => {
    vi.useFakeTimers();
    session.state = baseSession({ messages: [{ id: 5, content: '锚点' }] });
    renderThread(2, 0, '/apps/social/chat/2?msg=5');

    await act(async () => {
      await Promise.resolve();
    });

    expect(session.state.jumpToMessage).toHaveBeenCalledWith(5);
    expect(screen.getByTestId('message-list').getAttribute('data-highlight')).toBe('5');
    // 定位后 msg 参数应从 URL 清出，避免刷新重复定位
    expect(screen.getByTestId('location').textContent).toBe('/apps/social/chat/2');

    act(() => {
      vi.advanceTimersByTime(3000);
    });
    expect(screen.getByTestId('message-list').getAttribute('data-highlight')).toBe('0');
  });

  it('锚点定位失败时不设置高亮但同样清出 URL', async () => {
    session.state = baseSession({ jumpToMessage: vi.fn().mockResolvedValue(false) });
    renderThread(2, 0, '/apps/social/chat/2?msg=9');

    await waitFor(() => expect(screen.getByTestId('location').textContent).toBe('/apps/social/chat/2'));
    expect(screen.getByTestId('message-list').getAttribute('data-highlight')).toBe('0');
  });
});
