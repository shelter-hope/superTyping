import { afterEach, describe, expect, it, vi } from 'vitest';
import type { MessageDTO } from '@/types/chat';
import { IM_RECALL_WINDOW_MS } from './contracts';
import { byTime, canRecall, mergeMessages, previewText } from './messageMerge';

function message(overrides: Partial<MessageDTO> & Pick<MessageDTO, 'id'>): MessageDTO {
  return {
    senderId: 1,
    senderName: '我',
    receiverId: 2,
    content: '内容',
    sendTime: '2026-12-11T10:00:00',
    isRead: true,
    type: 'text',
    ...overrides,
  };
}

afterEach(() => {
  vi.useRealTimers();
});

describe('im/messageMerge', () => {
  it('byTime 按发送时间升序', () => {
    const early = message({ id: 1, sendTime: '2026-12-11T09:00:00' });
    const late = message({ id: 2, sendTime: '2026-12-11T10:00:00' });

    expect(byTime(early, late)).toBeLessThan(0);
    expect(byTime(late, early)).toBeGreaterThan(0);
  });

  it('优先按 clientMsgId 合并（本地消息换成服务端结果）', () => {
    const current = [message({ id: -1, clientMsgId: 'c-1', content: '发送中' })];
    const incoming = [message({ id: 10, clientMsgId: 'c-1', content: '已发送' })];

    const merged = mergeMessages(current, incoming);

    expect(merged).toHaveLength(1);
    expect(merged[0]).toMatchObject({ id: 10, clientMsgId: 'c-1', content: '已发送' });
  });

  it('无 clientMsgId 命中时按 id 合并，否则追加', () => {
    const current = [message({ id: 1, content: '旧' })];
    const merged = mergeMessages(current, [
      message({ id: 1, content: '新' }),
      message({ id: 2, content: '追加' }),
    ]);

    expect(merged.map((item) => item.content)).toEqual(['新', '追加']);
  });

  it('合并后按时间排序', () => {
    const current = [message({ id: 2, sendTime: '2026-12-11T10:00:00' })];
    const merged = mergeMessages(current, [
      message({ id: 1, sendTime: '2026-12-11T09:00:00' }),
    ]);

    expect(merged.map((item) => item.id)).toEqual([1, 2]);
  });

  it('canRecall：本人、未撤回、已落库且在时限内才可撤回', () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2026-12-11T10:01:00'));

    expect(canRecall(message({ id: 1, sendTime: '2026-12-11T10:00:00' }), 1)).toBe(true);
    expect(canRecall(message({ id: 1, sendTime: '2026-12-11T10:00:00' }), 2)).toBe(false);
    expect(canRecall(message({ id: 1, recalled: true }), 1)).toBe(false);
    expect(canRecall(message({ id: -1 }), 1)).toBe(false);
    expect(
      canRecall(
        message({
          id: 1,
          sendTime: new Date(Date.now() - IM_RECALL_WINDOW_MS - 1000).toISOString(),
        }),
        1
      )
    ).toBe(false);
  });

  it('previewText 覆盖撤回与各非文本类型', () => {
    expect(previewText(message({ id: 1, recalled: true }))).toBe('[已撤回]');
    expect(previewText(message({ id: 1, type: 'emoji' }))).toBe('[表情]');
    expect(previewText(message({ id: 1, type: 'sticker' }))).toBe('[表情包]');
    expect(previewText(message({ id: 1, type: 'image' }))).toBe('[图片]');
    expect(previewText(message({ id: 1, type: 'voice' }))).toBe('[语音]');
    expect(previewText(message({ id: 1, type: 'file', attachmentName: '报告.pdf' }))).toBe(
      '[文件] 报告.pdf'
    );
    expect(previewText(message({ id: 1, type: 'file' }))).toBe('[文件] ');
    expect(previewText(message({ id: 1, type: 'text', content: '你好' }))).toBe('你好');
  });
});
