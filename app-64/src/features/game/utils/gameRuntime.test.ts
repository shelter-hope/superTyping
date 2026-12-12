import { describe, expect, it } from 'vitest';
import {
  GAME_CANVAS_HEIGHT,
  GAME_CANVAS_WIDTH,
  applyPracticeWords,
  createAdaptiveConfig,
  createCharacterPool,
  createEngineConfig,
  createSpawnConfig,
  practiceWords,
  selectedCharsLabel,
} from './gameRuntime';
import type { GameConfig } from '@/types/game';

const baseConfig: GameConfig = {
  enableLowercase: true,
  enableUppercase: false,
  enableNumbers: false,
  enablePunctuation: false,
  enableOperators: false,
  enableSpecialChars: false,
  enableChinese: false,
  gameMode: 'endless',
  soundEnabled: true,
};

describe('game runtime loops', () => {
  it('records the selected character classes', () => {
    expect(selectedCharsLabel({ ...baseConfig, enableNumbers: true, enableChinese: true })).toBe('lower,number,chinese');
  });

  it('adds Chinese practice characters when that class is enabled', () => {
    const pool = createCharacterPool({ ...baseConfig, enableChinese: true, enableLowercase: false });
    expect(pool).toContain('的');
    expect(pool).not.toContain('a');
  });

  it('uses recommended words only when no dictionary id is selected', () => {
    expect(practiceWords({ ...baseConfig, gameMode: 'dictionary', customDictionary: ['alpha'] })).toEqual(['alpha']);
    expect(practiceWords({ ...baseConfig, gameMode: 'dictionary', customDictionary: ['alpha'], customDictIds: [3] })).toBeUndefined();
    expect(practiceWords({ ...baseConfig, gameMode: 'endless', customDictionary: ['alpha'] })).toBeUndefined();
  });

  it('replaces server targets with the recommended words', () => {
    const monsters = applyPracticeWords(
      [{ targetStr: 'server-a' }, { targetStr: 'server-b' }, { targetStr: 'server-c' }],
      ['one', 'two'],
    );
    expect(monsters?.map((monster) => monster.targetStr)).toEqual(['one', 'two', 'one']);
  });
});

describe('game runtime 字符池', () => {
  it('按开关拼装全部字符集', () => {
    const pool = createCharacterPool({
      ...baseConfig,
      enableUppercase: true,
      enableNumbers: true,
      enablePunctuation: true,
      enableOperators: true,
      enableSpecialChars: true,
      enableChinese: true,
    });

    expect(pool).toContain('a');
    expect(pool).toContain('Z');
    expect(pool).toContain('0');
    expect(pool).toContain(',');
    expect(pool).toContain('+');
    expect(pool).toContain('@');
    expect(pool).toContain('的');
    expect(pool).toHaveLength(26 + 26 + 10 + 8 + 7 + 7 + 20);
  });

  it('词库模式优先使用自定义词条', () => {
    const pool = createCharacterPool({
      ...baseConfig,
      gameMode: 'dictionary',
      customDictionary: ['alpha', 'beta'],
    });

    expect(pool).toEqual(['alpha', 'beta']);
  });

  it('未选择任何字符类型时回退到 a-e', () => {
    const pool = createCharacterPool({
      ...baseConfig,
      enableLowercase: false,
    });

    expect(pool).toEqual(['a', 'b', 'c', 'd', 'e']);
  });

  it('全部关闭时字符类型标签为空串', () => {
    expect(
      selectedCharsLabel({
        enableLowercase: false,
        enableUppercase: false,
        enableNumbers: false,
        enablePunctuation: false,
        enableOperators: false,
        enableSpecialChars: false,
        enableChinese: false,
      }),
    ).toBe('');
  });
});

describe('game runtime 推荐词', () => {
  it('去除空白词并忽略空列表', () => {
    expect(
      practiceWords({ ...baseConfig, gameMode: 'dictionary', customDictionary: [' a ', '  ', 'b'] }),
    ).toEqual(['a', 'b']);
    expect(
      practiceWords({ ...baseConfig, gameMode: 'dictionary', customDictionary: ['  '] }),
    ).toBeUndefined();
  });

  it('已选系统词库时不再用推荐词替换', () => {
    expect(
      practiceWords({
        ...baseConfig,
        gameMode: 'dictionary',
        customDictionary: ['alpha'],
        systemDictIds: [1],
      }),
    ).toBeUndefined();
  });

  it('缺少怪物或推荐词时原样返回', () => {
    expect(applyPracticeWords(undefined, ['a'])).toBeUndefined();
    const monsters = [{ targetStr: 'x' }];
    expect(applyPracticeWords(monsters, [])).toBe(monsters);
  });
});

describe('game runtime 引擎配置', () => {
  it('无尽模式使用固定画布与默认时长', () => {
    const config = createEngineConfig(baseConfig, { baseSpeed: 1, maxMonsters: 5 }, true);

    expect(config).toEqual({
      mode: 'ENDLESS',
      canvasWidth: GAME_CANVAS_WIDTH,
      canvasHeight: GAME_CANVAS_HEIGHT,
      playerY: 750,
      baseSpeed: 1,
      spawnInterval: 2500,
      maxMonsters: 5,
      roundDuration: 60000,
      enableSound: true,
      timeLimitSeconds: 60,
      survivalSpeedIncrease: 0.1,
    });
  });

  it('限时模式使用 TIMED 与自定义时长 / 加速', () => {
    const config = createEngineConfig(
      { ...baseConfig, gameMode: 'limit', timeLimitSeconds: 90, survivalSpeedIncrease: 0.2 },
      { baseSpeed: 2, maxMonsters: 8 },
      false,
    );

    expect(config.mode).toBe('TIMED');
    expect(config.timeLimitSeconds).toBe(90);
    expect(config.survivalSpeedIncrease).toBe(0.2);
    expect(config.enableSound).toBe(false);
  });

  it('自适应配置对怪物数量做上下限约束', () => {
    const low = createAdaptiveConfig({ baseSpeed: 1, maxMonsters: 1 });
    expect(low.minMonsters).toBe(1);
    expect(low.maxMonsters).toBe(12);

    const high = createAdaptiveConfig({ baseSpeed: 1, maxMonsters: 20 });
    expect(high.minMonsters).toBe(3);
    expect(high.maxMonsters).toBe(20);
    expect(high.targetAccuracy).toBe(80);
  });

  it('出怪配置使用固定权重', () => {
    expect(createSpawnConfig()).toMatchObject({
      normalWeight: 60,
      attackerWeight: 15,
      evasiveWeight: 15,
      smartWeight: 10,
      minLength: 3,
      maxLength: 10,
      preferredLength: 5,
    });
  });
});
