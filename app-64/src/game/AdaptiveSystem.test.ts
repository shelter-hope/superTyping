import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { AdaptiveConfig, GameStats } from './types';
import { AdaptiveSystem } from './AdaptiveSystem';

const CONFIG: AdaptiveConfig = {
  targetAccuracy: 90,
  speedAdjustThreshold: 5,
  difficultyAdjustInterval: 1000,
  minSpeed: 1,
  maxSpeed: 10,
  minMonsters: 1,
  maxMonsters: 5,
};

function stats(accuracy: number): GameStats {
  return {
    mode: 'ENDLESS',
    score: 0,
    round: 1,
    totalChars: 10,
    correctChars: 10,
    errorChars: 0,
    accuracy,
    speed: 100,
    peakSpeed: 120,
    startTime: 0,
    currentTime: 1000,
    monstersKilled: 0,
    longestStreak: 0,
    currentStreak: 0,
  };
}

beforeEach(() => {
  vi.useFakeTimers();
  vi.setSystemTime(new Date('2026-12-11T10:00:00'));
});

afterEach(() => {
  vi.useRealTimers();
});

describe('game/AdaptiveSystem 难度调节', () => {
  it('未到调整间隔时不调整', () => {
    const handler = vi.fn();
    const system = new AdaptiveSystem(CONFIG, 5, 3, handler);

    system.update(stats(95));

    expect(system.getCurrentSpeed()).toBe(5);
    expect(system.getCurrentMaxMonsters()).toBe(3);
    expect(handler).not.toHaveBeenCalled();
  });

  it('高准确率加速并增加怪物数量，发出调整事件', () => {
    const handler = vi.fn();
    const system = new AdaptiveSystem(CONFIG, 5, 3, handler);
    vi.setSystemTime(Date.now() + CONFIG.difficultyAdjustInterval);

    system.update(stats(95));

    expect(system.getCurrentSpeed()).toBeCloseTo(5.15);
    expect(system.getCurrentMaxMonsters()).toBe(4);
    expect(handler).toHaveBeenCalledWith({
      type: 'DIFFICULTY_ADJUSTED',
      newSpeed: expect.closeTo(5.15),
      newMaxMonsters: 4,
    });
  });

  it('中等准确率小幅加速', () => {
    const system = new AdaptiveSystem(CONFIG, 5, 3);
    vi.setSystemTime(Date.now() + CONFIG.difficultyAdjustInterval);

    system.update(stats(87));

    expect(system.getCurrentSpeed()).toBeCloseTo(5.1);
    expect(system.getCurrentMaxMonsters()).toBe(4);
  });

  it('低准确率降速并减少怪物数量', () => {
    const system = new AdaptiveSystem(CONFIG, 5, 3);
    vi.setSystemTime(Date.now() + CONFIG.difficultyAdjustInterval);

    system.update(stats(50));

    expect(system.getCurrentSpeed()).toBeCloseTo(4.9);
    expect(system.getCurrentMaxMonsters()).toBe(2);
  });

  it('极低准确率更大幅度降速', () => {
    const system = new AdaptiveSystem(CONFIG, 5, 3);
    vi.setSystemTime(Date.now() + CONFIG.difficultyAdjustInterval);

    system.update(stats(30));

    expect(system.getCurrentSpeed()).toBeCloseTo(4.8);
    expect(system.getCurrentMaxMonsters()).toBe(2);
  });

  it('中间区间准确率不调整也不发事件', () => {
    const handler = vi.fn();
    const system = new AdaptiveSystem(CONFIG, 5, 3, handler);
    vi.setSystemTime(Date.now() + CONFIG.difficultyAdjustInterval);

    system.update(stats(70));

    expect(system.getCurrentSpeed()).toBe(5);
    expect(system.getCurrentMaxMonsters()).toBe(3);
    expect(handler).not.toHaveBeenCalled();
  });

  it('达到上下限后不再变化', () => {
    const handler = vi.fn();
    const system = new AdaptiveSystem(CONFIG, 5, 3, handler);
    system.setCurrentSpeed(10);
    system.setCurrentMaxMonsters(5);
    vi.setSystemTime(Date.now() + CONFIG.difficultyAdjustInterval);

    system.update(stats(95));

    expect(system.getCurrentSpeed()).toBe(10);
    expect(system.getCurrentMaxMonsters()).toBe(5);
    expect(handler).not.toHaveBeenCalled();
  });

  it('速度倍数与外部设置值参与钳制', () => {
    const system = new AdaptiveSystem(CONFIG, 5, 3);

    system.setSpeedMultiplier(1.5);
    expect(system.getCurrentSpeed()).toBeCloseTo(7.5);

    system.setSpeedMultiplier(1);
    system.setCurrentSpeed(99);
    expect(system.getCurrentSpeed()).toBe(10);
    system.setCurrentSpeed(-1);
    expect(system.getCurrentSpeed()).toBe(1);

    system.setCurrentMaxMonsters(0);
    expect(system.getCurrentMaxMonsters()).toBe(1);
    system.setCurrentMaxMonsters(99);
    expect(system.getCurrentMaxMonsters()).toBe(5);
  });
});

describe('game/AdaptiveSystem 字符统计与推荐', () => {
  it('记录字符输入并计算准确率', () => {
    const system = new AdaptiveSystem(CONFIG, 5, 3);

    system.recordCharacterInput('a', true);
    system.recordCharacterInput('a', false);
    system.recordCharacterInput('a', true);

    const [stat] = system.getAllCharacterStats();
    expect(stat).toMatchObject({ char: 'a', correctCount: 2, errorCount: 1 });
    expect(stat.accuracy).toBeCloseTo(2 / 3);
  });

  it('易错字符只统计使用满 5 次并按错误率倒序', () => {
    const system = new AdaptiveSystem(CONFIG, 5, 3);
    for (let i = 0; i < 4; i += 1) system.recordCharacterInput('a', false);
    for (let i = 0; i < 5; i += 1) system.recordCharacterInput('a', false);

    for (let i = 0; i < 5; i += 1) system.recordCharacterInput('b', i === 0);

    const weak = system.getWeakCharacters(1);

    expect(weak).toHaveLength(1);
    expect(weak[0].char).toBe('a');
  });

  it('推荐长度与类型权重按准确率分档', () => {
    const system = new AdaptiveSystem(CONFIG, 5, 3);

    expect(system.getRecommendedLength(80)).toBe(6);
    expect(system.getRecommendedLength(50)).toBe(3);
    expect(system.getRecommendedLength(70)).toBe(4);

    expect(system.getRecommendedTypeWeights(80)).toEqual({
      normalWeight: 50,
      attackerWeight: 20,
      evasiveWeight: 15,
      smartWeight: 15,
    });
    expect(system.getRecommendedTypeWeights(70)).toEqual({
      normalWeight: 60,
      attackerWeight: 15,
      evasiveWeight: 15,
      smartWeight: 10,
    });
    expect(system.getRecommendedTypeWeights(40)).toEqual({
      normalWeight: 80,
      attackerWeight: 10,
      evasiveWeight: 5,
      smartWeight: 5,
    });
  });

  it('生成报告包含弱项、难度排序与混淆对建议', () => {
    const system = new AdaptiveSystem(CONFIG, 5, 3);
    for (let i = 0; i < 5; i += 1) {
      system.recordCharacterInput('s', false);
      system.recordCharacterInput('t', false);
    }

    const report = system.generateReport();

    expect(report.stats.totalCharacters).toBe(2);
    expect(report.stats.averageAccuracy).toBe(0);
    expect(report.weakCharacters.map((item) => item.char)).toEqual(['s', 't']);
    expect(report.recommendations).toContain("重点练习字符: 's', 't'");
    expect(report.recommendations).toContain('建议降低游戏速度，专注于准确率提升');
    expect(report.recommendations).toContain("注意区分 's' 和 't'");
  });

  it('高准确率报告给出提升难度建议', () => {
    const system = new AdaptiveSystem(CONFIG, 5, 3);
    for (let i = 0; i < 5; i += 1) system.recordCharacterInput('a', true);

    const report = system.generateReport();

    expect(report.stats.averageAccuracy).toBe(1);
    expect(report.recommendations).toContain('准确率优秀！可以尝试更高难度');
  });
});

describe('game/AdaptiveSystem 状态管理', () => {
  it('重置清空字符统计', () => {
    const system = new AdaptiveSystem(CONFIG, 5, 3);
    system.recordCharacterInput('a', true);

    system.reset();

    expect(system.getAllCharacterStats()).toEqual([]);
  });

  it('导出与导入保持当前速度、怪物数与字符统计', () => {
    const source = new AdaptiveSystem(CONFIG, 5, 3);
    source.recordCharacterInput('a', true);
    source.setCurrentSpeed(7);
    source.setCurrentMaxMonsters(4);

    const target = new AdaptiveSystem(CONFIG, 1, 1);
    target.importData(source.exportData());

    expect(target.getCurrentSpeed()).toBe(7);
    expect(target.getCurrentMaxMonsters()).toBe(4);
    expect(target.getAllCharacterStats()).toHaveLength(1);
  });

  it('可替换事件处理器', () => {
    const handler = vi.fn();
    const system = new AdaptiveSystem(CONFIG, 5, 3);
    system.setEventHandler(handler);
    vi.setSystemTime(Date.now() + CONFIG.difficultyAdjustInterval);

    system.update(stats(95));

    expect(handler).toHaveBeenCalledTimes(1);
  });
});
