/**
 * 字符类型开关与后端 charTypes 的双向映射。
 * 职责边界：只做纯数据转换；顺序固定为 lower,upper,number,punct,operator,special,chinese，
 * 与 selectedCharsLabel 的输出顺序保持一致，避免上报摘要漂移。
 */
import type { GameConfig } from '@/types/game';

export const GLYPH_OPTIONS = [
  { key: 'enableLowercase' as const, label: '小写字母', sample: 'a-z' },
  { key: 'enableUppercase' as const, label: '大写字母', sample: 'A-Z' },
  { key: 'enableNumbers' as const, label: '数字', sample: '0-9' },
  { key: 'enablePunctuation' as const, label: '标点', sample: ',.!?;:\'"' },
  { key: 'enableOperators' as const, label: '运算符', sample: '+-*/=<>' },
  { key: 'enableSpecialChars' as const, label: '特殊字符', sample: '@#$%^&*' },
  { key: 'enableChinese' as const, label: '中文字符', sample: '汉字' },
];

export type GlyphFlagKey = (typeof GLYPH_OPTIONS)[number]['key'];

const GLYPH_TO_TYPE: Record<GlyphFlagKey, string> = {
  enableLowercase: 'lower',
  enableUppercase: 'upper',
  enableNumbers: 'number',
  enablePunctuation: 'punct',
  enableOperators: 'operator',
  enableSpecialChars: 'special',
  enableChinese: 'chinese',
};

export function charTypesFromConfig(config: Pick<GameConfig, GlyphFlagKey>): string[] {
  return GLYPH_OPTIONS.filter((glyph) => config[glyph.key]).map((glyph) => GLYPH_TO_TYPE[glyph.key]);
}

/** 兼容后端新字段 charTypes 与旧字段 charType（逗号分隔）。 */
export function glyphFlagsFromCharTypes(source: {
  charTypes?: string[];
  charType?: string;
}): Record<GlyphFlagKey, boolean> {
  const types = new Set(
    (source.charTypes ?? (source.charType ? source.charType.split(',') : []))
      .map((item) => item.trim())
      .filter(Boolean),
  );
  return Object.fromEntries(
    GLYPH_OPTIONS.map((glyph) => [glyph.key, types.has(GLYPH_TO_TYPE[glyph.key])]),
  ) as Record<GlyphFlagKey, boolean>;
}

export function countSelectedGlyphs(config: Pick<GameConfig, GlyphFlagKey>): number {
  return GLYPH_OPTIONS.filter((glyph) => config[glyph.key]).length;
}
