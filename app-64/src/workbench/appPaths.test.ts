import { describe, expect, it } from 'vitest';
import { SOCIAL_PATHS } from './appPaths';

describe('workbench/appPaths', () => {
  it('社交应用固定路径使用正式地址', () => {
    expect(SOCIAL_PATHS.messages).toBe('/apps/social/messages');
    expect(SOCIAL_PATHS.friends).toBe('/apps/social/friends');
  });

  it('会话路径同时接受数字与字符串 id', () => {
    expect(SOCIAL_PATHS.chat(12)).toBe('/apps/social/chat/12');
    expect(SOCIAL_PATHS.chat('12')).toBe('/apps/social/chat/12');
    expect(SOCIAL_PATHS.groupChat(9)).toBe('/apps/social/chat/group/9');
    expect(SOCIAL_PATHS.groupChat('9')).toBe('/apps/social/chat/group/9');
  });
});
