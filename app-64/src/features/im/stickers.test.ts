import { describe, expect, it } from 'vitest';
import { STICKERS, isSticker, stickerSrc } from './stickers';

describe('features/im stickers', () => {
  it('贴纸资源路径按 id 拼装', () => {
    expect(stickerSrc('smile')).toBe('/stickers/smile.svg');
  });

  it('已知 id 判定为贴纸，未知 id 返回 false', () => {
    STICKERS.forEach((sticker) => {
      expect(isSticker(sticker.id)).toBe(true);
    });
    expect(isSticker('unknown')).toBe(false);
  });

  it('贴纸 id 唯一', () => {
    expect(new Set(STICKERS.map((sticker) => sticker.id)).size).toBe(STICKERS.length);
  });
});
