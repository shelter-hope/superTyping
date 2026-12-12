import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { FAILED_REPLY_TEXT, SUGGESTIONS, sessionTimeText } from './format';

beforeEach(() => {
  vi.useFakeTimers();
  vi.setSystemTime(new Date(2026, 11, 11, 10, 0, 0));
});

afterEach(() => {
  vi.useRealTimers();
});

describe('aichat/format', () => {
  it('空值与非法时间返回空串', () => {
    expect(sessionTimeText()).toBe('');
    expect(sessionTimeText('')).toBe('');
    expect(sessionTimeText('not-a-date')).toBe('');
  });

  it('今天显示 HH:mm', () => {
    expect(sessionTimeText(new Date(2026, 11, 11, 9, 5).toISOString())).toBe('09:05');
  });

  it('今年非今天显示 MM-DD', () => {
    expect(sessionTimeText(new Date(2026, 0, 5, 8, 9).toISOString())).toBe('01-05');
  });

  it('跨年显示完整日期', () => {
    expect(sessionTimeText(new Date(2025, 5, 3, 8, 0).toISOString())).toBe('2025-06-03');
  });

  it('失败提示与推荐问题保持稳定文案', () => {
    expect(FAILED_REPLY_TEXT).toContain('重新发送');
    expect(SUGGESTIONS).toHaveLength(3);
    expect(SUGGESTIONS.every((text) => text.length > 0)).toBe(true);
  });
});
