import { describe, expect, it } from 'vitest';
import { GLYPH_OPTIONS, charTypesFromConfig, countSelectedGlyphs, glyphFlagsFromCharTypes } from './glyphs';
import type { GameConfig } from '@/types/game';

function flags(overrides: Partial<GameConfig> = {}): Pick<GameConfig, (typeof GLYPH_OPTIONS)[number]['key']> {
  return {
    enableLowercase: false,
    enableUppercase: false,
    enableNumbers: false,
    enablePunctuation: false,
    enableOperators: false,
    enableSpecialChars: false,
    enableChinese: false,
    ...overrides,
  };
}

describe('prepare/glyphs', () => {
  it('按固定顺序把开关映射为后端字符类型', () => {
    const config = flags({
      enableChinese: true,
      enableLowercase: true,
      enableNumbers: true,
    });

    expect(charTypesFromConfig(config)).toEqual(['lower', 'number', 'chinese']);
  });

  it('无开关选中时返回空数组', () => {
    expect(charTypesFromConfig(flags())).toEqual([]);
  });

  it('优先解析 charTypes，兼容旧的逗号分隔 charType', () => {
    expect(glyphFlagsFromCharTypes({ charTypes: ['lower', ' special '] })).toMatchObject({
      enableLowercase: true,
      enableSpecialChars: true,
      enableUppercase: false,
    });
    expect(glyphFlagsFromCharTypes({ charType: 'upper,number' })).toMatchObject({
      enableUppercase: true,
      enableNumbers: true,
      enableLowercase: false,
    });
  });

  it('空响应时全部开关为 false', () => {
    expect(Object.values(glyphFlagsFromCharTypes({})).every((value) => value === false)).toBe(true);
  });

  it('统计已选字符类型数量', () => {
    expect(countSelectedGlyphs(flags())).toBe(0);
    expect(countSelectedGlyphs(flags({ enableLowercase: true, enableChinese: true }))).toBe(2);
  });
});
