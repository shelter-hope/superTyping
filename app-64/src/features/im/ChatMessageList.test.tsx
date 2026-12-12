// @vitest-environment jsdom
/**
 * ChatMessageList 组件测试：空态、收发气泡、群成员名、引用/撤回/已读、操作按钮与附件类型。
 * 附件 URL 与媒体气泡以替身注入，避免依赖 Blob/audio 的真实浏览器行为。
 */
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

vi.mock('./attachmentBlob', () => ({ useAttachmentObjectUrl: () => 'blob:attachment' }));
vi.mock('./mediaBubbles', () => ({
  StickerImage: ({ attachmentId }: { attachmentId: string }) => (
    <span data-testid="sticker-image">{attachmentId}</span>
  ),
  VoiceBubble: ({ attachmentId }: { attachmentId: string }) => (
    <span data-testid="voice-bubble">{attachmentId}</span>
  ),
}));

import { ChatMessageList } from './ChatMessageList';
import type { GroupMemberDTO, MessageDTO } from '@/types/database';

const members: GroupMemberDTO[] = [{ userId: 9, username: '小明', role: 2, muted: false }];

function messageOf(patch: Partial<MessageDTO> = {}): MessageDTO {
  return {
    id: 1,
    senderId: 2,
    senderName: '好友',
    receiverId: 1,
    content: '你好',
    sendTime: new Date().toISOString(),
    isRead: false,
    type: 'text',
    ...patch,
  };
}

function renderList(messages: MessageDTO[], overrides: Partial<Parameters<typeof ChatMessageList>[0]> = {}) {
  const props = {
    messages,
    userId: 1,
    username: '我',
    isGroup: false,
    members,
    friendName: '好友',
    highlightId: 0,
    onRecall: vi.fn(),
    onQuote: vi.fn(),
    onForward: vi.fn(),
    onSaveFile: vi.fn(),
    ...overrides,
  };
  render(<ChatMessageList {...props} />);
  return props;
}

afterEach(cleanup);

describe('features/im ChatMessageList', () => {
  it('无消息时展示空态', () => {
    renderList([]);
    expect(screen.getByText('还没有消息 · NO MESSAGE')).toBeTruthy();
  });

  it('自己的文本消息展示已读状态与操作按钮', () => {
    const props = renderList([messageOf({ id: 5, senderId: 1, content: '我发出的', isRead: true })]);

    expect(screen.getByText('我发出的')).toBeTruthy();
    expect(screen.getByText('已读')).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: /撤回/ }));
    fireEvent.click(screen.getByRole('button', { name: /引用/ }));
    fireEvent.click(screen.getByRole('button', { name: /转发/ }));
    expect(props.onRecall).toHaveBeenCalledTimes(1);
    expect(props.onQuote).toHaveBeenCalledTimes(1);
    expect(props.onForward).toHaveBeenCalledTimes(1);
  });

  it('对方的群消息用成员名兜底，未读不显示已读标记', () => {
    renderList([messageOf({ id: 6, senderId: 9, senderName: '', content: '群消息' })], {
      isGroup: true,
      userId: 1,
    });

    expect(screen.getAllByText('小明').length).toBeGreaterThanOrEqual(1);
    expect(screen.queryByText('已读')).toBeNull();
    expect(screen.queryByText('未读')).toBeNull();
    expect(screen.queryByRole('button', { name: /撤回/ })).toBeNull();
  });

  it('引用快照与撤回态按状态隐藏操作', () => {
    renderList([
      messageOf({ id: 7, quoteMessageId: 3, quotePreview: '原消息摘要' }),
      messageOf({ id: 8, senderId: 1, recalled: true, content: '被撤回', isRead: false }),
    ]);

    expect(screen.getByText('原消息摘要')).toBeTruthy();
    expect(screen.getByText('已撤回')).toBeTruthy();
    expect(screen.queryByText('被撤回')).toBeNull();
  });

  it('表情、图片、表情包、语音与文件按类型渲染', () => {
    const props = renderList([
      messageOf({ id: 11, type: 'emoji', content: '🎉' }),
      messageOf({ id: 12, type: 'image', content: '31' }),
      messageOf({ id: 13, type: 'sticker', content: '32' }),
      messageOf({ id: 14, type: 'voice', content: '33' }),
      messageOf({ id: 15, type: 'file', content: '34', attachmentName: '报告.pdf' }),
    ]);

    expect(screen.getByText('🎉')).toBeTruthy();
    expect(screen.getByAltText('聊天图片').getAttribute('src')).toBe('blob:attachment');
    expect(screen.getByTestId('sticker-image').textContent).toBe('32');
    expect(screen.getByTestId('voice-bubble').textContent).toBe('33');

    fireEvent.click(screen.getByRole('button', { name: /报告\.pdf/ }));
    expect(props.onSaveFile).toHaveBeenCalledWith(expect.objectContaining({ id: 15 }));
  });

  it('搜索命中的消息行高亮', () => {
    const { container } = render(
      <ChatMessageList
        messages={[messageOf({ id: 21 })]}
        userId={1}
        isGroup={false}
        members={[]}
        highlightId={21}
        onRecall={vi.fn()}
        onQuote={vi.fn()}
        onForward={vi.fn()}
        onSaveFile={vi.fn()}
      />
    );
    const row = container.querySelector('[data-mid="21"]');
    expect(row?.className).toContain('bg-accent/20');
  });
});
