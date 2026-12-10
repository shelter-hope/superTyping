import { describe, expect, it } from 'vitest';
import type { GameConfig } from '@/types/game';
import type { CustomDictionary } from '@/types/database';
import { buildRecommendApplication, resolveStartConfig } from './selection';

function config(overrides: Partial<GameConfig> = {}): GameConfig {
  return {
    enableLowercase: true,
    enableUppercase: false,
    enableNumbers: true,
    enablePunctuation: false,
    enableOperators: false,
    enableSpecialChars: false,
    enableChinese: false,
    gameMode: 'endless',
    soundEnabled: true,
    ...overrides,
  };
}

function dictionary(overrides: Partial<CustomDictionary> = {}): CustomDictionary {
  return {
    dictId: 7,
    name: '代码关键字',
    wordCount: 2,
    words: ['const', 'return'],
    ...overrides,
  } as CustomDictionary;
}

describe('prepare/selection', () => {
  it('推荐词存在时切到词库模式并选中推荐词库', () => {
    const application = buildRecommendApplication(config(), {
      focusChars: [],
      previewWords: ['alpha', 'beta'],
    });

    expect(application.patch).toMatchObject({
      gameMode: 'dictionary',
      customDictionary: ['alpha', 'beta'],
      customDictIds: [],
      systemDictIds: [],
    });
    expect(application.selectedDictId).toBe('recommend');
    expect(application.selectedSystemDictId).toBe('');
    expect(application.description).toContain('2 个推荐练习词');
  });

  it('无推荐词时沿用建议模式且不重置已选词库', () => {
    const application = buildRecommendApplication(config(), { focusChars: [], suggestedMode: 'limit' });

    expect(application.patch).toEqual({ gameMode: 'limit' });
    expect(application.selectedDictId).toBeUndefined();
    expect(application.description).toContain('无尽适应');
  });

  it('非词库模式开局只补字符摘要', () => {
    const resolution = resolveStartConfig(config({ gameMode: 'limit' }), [], '', '');

    expect(resolution.error).toBeUndefined();
    expect(resolution.patch).toEqual({ selectedChars: 'lower,number' });
  });

  it('词库模式未选择任何来源时拦截', () => {
    const resolution = resolveStartConfig(config({ gameMode: 'dictionary' }), [], '', '');

    expect(resolution.error?.title).toBe('请选择词库');
    expect(resolution.patch).toBeUndefined();
  });

  it('选择的词库不存在时拦截', () => {
    const resolution = resolveStartConfig(config({ gameMode: 'dictionary' }), [], '99', '');

    expect(resolution.error?.title).toBe('词库不存在');
  });

  it('空词库拦截且不写入配置', () => {
    const empty = dictionary({ wordCount: 0, words: [] });
    const resolution = resolveStartConfig(config({ gameMode: 'dictionary' }), [empty], '7', '');

    expect(resolution.error?.title).toBe('词库是空的');
  });

  it('选中自定义词库时写入词语与词库 id', () => {
    const resolution = resolveStartConfig(config({ gameMode: 'dictionary' }), [dictionary()], '7', '');

    expect(resolution.error).toBeUndefined();
    expect(resolution.patch).toMatchObject({
      customDictionary: ['const', 'return'],
      customDictIds: [7],
      systemDictIds: [],
    });
  });

  it('仅选系统词库时写入系统 id', () => {
    const resolution = resolveStartConfig(config({ gameMode: 'dictionary' }), [], '', '12');

    expect(resolution.error).toBeUndefined();
    expect(resolution.patch).toMatchObject({
      customDictIds: [],
      systemDictIds: [12],
    });
  });

  it('推荐词已被清空时不能仅凭 recommend 占位开局', () => {
    const resolution = resolveStartConfig(
      config({ gameMode: 'dictionary', customDictionary: [] }),
      [],
      'recommend',
      '',
    );

    expect(resolution.error?.title).toBe('请选择词库');
  });
});
