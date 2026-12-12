import { describe, expect, it } from 'vitest';
import { PREPARE_MODES } from './modes';

describe('prepare/modes', () => {
  it('模式值与后端 gameMode 对齐且顺序稳定', () => {
    expect(PREPARE_MODES.map((mode) => mode.value)).toEqual(['endless', 'limit', 'dictionary']);
  });

  it('每个模式都有完整展示文案', () => {
    for (const mode of PREPARE_MODES) {
      expect(mode.title.trim()).not.toBe('');
      expect(mode.en.trim()).not.toBe('');
      expect(mode.desc.trim()).not.toBe('');
    }
  });
});
