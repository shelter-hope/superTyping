import { describe, expect, it } from 'vitest';
import { INK, INK_FONT_MONO, INK_FONT_SERIF, MONSTER_INK } from './inkPalette';
import type { MonsterType } from './types';

describe('game/inkPalette', () => {
  it('墨色色板为稳定的深色底与朱红标记', () => {
    expect(INK.bg).toBe(0x14120f);
    expect(INK.vermilion).toBe(0xce3a2a);
    expect(INK.cream).toBe(0xf4efe4);
  });

  it('四种怪兽类型均有颜色与标签，且标签唯一', () => {
    const types: MonsterType[] = ['NORMAL', 'ATTACKER', 'EVASIVE', 'SMART'];
    const labels = types.map((type) => MONSTER_INK[type].label);

    for (const type of types) {
      expect(MONSTER_INK[type].color).toBeTypeOf('number');
    }
    expect(new Set(labels).size).toBe(types.length);
  });

  it('字体栈包含中文与等宽回退', () => {
    expect(INK_FONT_SERIF).toContain('Noto Serif SC');
    expect(INK_FONT_SERIF).toContain('serif');
    expect(INK_FONT_MONO).toContain('JetBrains Mono');
    expect(INK_FONT_MONO).toContain('monospace');
  });
});
