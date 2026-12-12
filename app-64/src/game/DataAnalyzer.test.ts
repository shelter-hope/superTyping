import { afterEach, describe, expect, it, vi } from 'vitest';
import type { CharacterStat, RoundStats } from '@/types/stats';
import { DataAnalyzer } from './DataAnalyzer';

const analyzer = new DataAnalyzer();

function charStat(overrides: Partial<CharacterStat> & Pick<CharacterStat, 'charValue'>): CharacterStat {
  return {
    statId: 1,
    userId: 1,
    charType: '',
    totalAttempts: 1,
    correctAttempts: 1,
    errorCount: 0,
    averageAccuracy: 100,
    recentAccuracy: 100,
    ...overrides,
  };
}

function round(overrides: Partial<RoundStats> = {}): RoundStats {
  return {
    roundNumber: 1,
    score: 100,
    accuracy: 90,
    speed: 120,
    monsterCount: 2,
    monstersDestroyed: 2,
    avgStringLength: 4,
    difficultyCoefficient: 1,
    charErrors: {},
    ...overrides,
  };
}

afterEach(() => {
  vi.restoreAllMocks();
});

describe('game/DataAnalyzer 字符统计', () => {
  it('按字符类型累计尝试次数', () => {
    const result = analyzer.analyzeCharTypeDistribution([
      charStat({ charValue: 'a', totalAttempts: 2 }),
      charStat({ charValue: 'Z', totalAttempts: 3 }),
      charStat({ charValue: '5', totalAttempts: 4 }),
      charStat({ charValue: ',', totalAttempts: 5 }),
      charStat({ charValue: '中', totalAttempts: 6 }),
      charStat({ charValue: '@', totalAttempts: 7 }),
    ]);

    expect(result).toEqual({
      lowercase: 2,
      uppercase: 3,
      number: 4,
      punctuation: 5,
      special: 7,
      chinese: 6,
    });
  });

  it('易错字符按错误次数倒序并支持 TopN 与默认类型', () => {
    const stats = [
      charStat({ charValue: 'a', errorCount: 1 }),
      charStat({ charValue: 'b', errorCount: 5 }),
      charStat({ charValue: 'c', errorCount: 3, charType: 'custom', averageAccuracy: null }),
    ];

    const top = analyzer.getTopErrorChars(stats, 2);

    expect(top.map((item) => item.character)).toEqual(['b', 'c']);
    expect(top[1]).toMatchObject({ charType: 'custom', accuracy: 0 });
  });

  it('易错字符占比只统计准确率低于 70 的字符', () => {
    expect(analyzer.calculateErrorCharRatio([])).toBe(0);
    expect(
      analyzer.calculateErrorCharRatio([
        charStat({ charValue: 'a', averageAccuracy: 69 }),
        charStat({ charValue: 'b', averageAccuracy: 70 }),
        charStat({ charValue: 'c', averageAccuracy: null }),
      ])
    ).toBeCloseTo(2 / 3);
  });

  it('字符串长度分布计算均值、极值与取整分布', () => {
    expect(analyzer.analyzeStringLengthDistribution([])).toEqual({
      avgLength: 0,
      minLength: 0,
      maxLength: 0,
      distribution: {},
    });

    const result = analyzer.analyzeStringLengthDistribution([
      round({ avgStringLength: 3 }),
      round({ avgStringLength: 3.6 }),
      round({ avgStringLength: 5 }),
    ]);

    expect(result.minLength).toBe(3);
    expect(result.maxLength).toBe(5);
    expect(result.avgLength).toBeCloseTo((3 + 3.6 + 5) / 3);
    expect(result.distribution).toEqual({ 3: 1, 4: 1, 5: 1 });
  });

  it('综合字符分析汇总总数与唯一字符数', () => {
    const result = analyzer.analyzeCharacterStats(
      [charStat({ charValue: 'a', totalAttempts: 2 }), charStat({ charValue: 'b', totalAttempts: 3 })],
      [round()]
    );

    expect(result.totalCharacters).toBe(5);
    expect(result.uniqueCharacters).toBe(2);
    expect(result.topErrorChars).toHaveLength(2);
  });
});

describe('game/DataAnalyzer 模型分析', () => {
  it('空轮次返回 0', () => {
    expect(analyzer.calculateAvgAccuracy([])).toBe(0);
    expect(analyzer.calculatePeakAccuracy([])).toBe(0);
    expect(analyzer.calculateAvgSpeed([])).toBe(0);
    expect(analyzer.calculatePeakSpeed([])).toBe(0);
    expect(analyzer.calculateAvgCharErrorRate([])).toBe(0);
  });

  it('计算均值、峰值与字符错误率', () => {
    const rounds = [
      round({ accuracy: 80, speed: 100, monsterCount: 2, avgStringLength: 5, charErrors: { a: 1, b: 1 } }),
      round({ accuracy: 90, speed: 140, monsterCount: 3, avgStringLength: 4, charErrors: { c: 2 } }),
    ];

    expect(analyzer.calculateAvgAccuracy(rounds)).toBe(85);
    expect(analyzer.calculatePeakAccuracy(rounds)).toBe(90);
    expect(analyzer.calculateAvgSpeed(rounds)).toBe(120);
    expect(analyzer.calculatePeakSpeed(rounds)).toBe(140);
    expect(analyzer.calculateAvgCharErrorRate(rounds)).toBeCloseTo(4 / 22);
  });

  it('总字符数为 0 时错误率为 0', () => {
    expect(analyzer.calculateAvgCharErrorRate([round({ monsterCount: 0, avgStringLength: 0 })])).toBe(0);
  });

  it('综合模型分析输出趋势数组', () => {
    const rounds = [
      round({ accuracy: 80, speed: 100, difficultyCoefficient: 1.1 }),
      round({ accuracy: 95, speed: 150, difficultyCoefficient: 1.3 }),
    ];

    const result = analyzer.analyzeModelData(rounds, [charStat({ charValue: 'a', averageAccuracy: 50 })]);

    expect(result).toMatchObject({
      avgAccuracy: 87.5,
      peakAccuracy: 95,
      avgSpeed: 125,
      peakSpeed: 150,
      roundCount: 2,
      errorCharRatio: 1,
      difficultyTrend: [1.1, 1.3],
      speedTrend: [100, 150],
      accuracyTrend: [80, 95],
    });
  });
});

describe('game/DataAnalyzer 生成策略', () => {
  it('无易错字符或变异率为 0 时原样返回', () => {
    expect(analyzer.generateTargetString('abc', [])).toBe('abc');
    expect(
      analyzer.generateTargetString('abc', [{ character: 'x', errorCount: 1, totalAttempts: 1, accuracy: 0, charType: 'special' }], 0)
    ).toBe('abc');
  });

  it('按指定变异率替换字符', () => {
    vi.spyOn(Math, 'random').mockReturnValue(0);
    const result = analyzer.generateTargetString(
      'abcd',
      [{ character: 'x', errorCount: 1, totalAttempts: 1, accuracy: 0, charType: 'special' }],
      0.25
    );

    expect(result).toBe('xbcd');
  });

  it('字符串长度始终限制在 1–15 之间', () => {
    for (let i = 0; i < 50; i += 1) {
      const length = analyzer.generateStringLength(8);
      expect(Number.isInteger(length)).toBe(true);
      expect(length).toBeGreaterThanOrEqual(1);
      expect(length).toBeLessThanOrEqual(15);
    }
    expect(analyzer.generateStringLength(5, 0)).toBe(5);
  });

  it('按累计占比生成怪物类型', () => {
    const ratios = { normal: 10, attacker: 20, evasive: 30, smart: 40 };

    vi.spyOn(Math, 'random').mockReturnValueOnce(0.05);
    expect(analyzer.generateMonsterType(ratios)).toBe('NORMAL');

    vi.spyOn(Math, 'random').mockReturnValueOnce(0.15);
    expect(analyzer.generateMonsterType(ratios)).toBe('ATTACKER');

    vi.spyOn(Math, 'random').mockReturnValueOnce(0.35);
    expect(analyzer.generateMonsterType(ratios)).toBe('EVASIVE');

    vi.spyOn(Math, 'random').mockReturnValueOnce(0.95);
    expect(analyzer.generateMonsterType(ratios)).toBe('SMART');
  });

  it('易错字符增强按比例放大出现概率', () => {
    expect(analyzer.calculateEnhancedProbability(0.2, 0.5)).toBeCloseTo(0.3);
  });
});
