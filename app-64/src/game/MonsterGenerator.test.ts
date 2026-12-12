import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { CharacterStat, Monster, MonsterSpawnConfig } from './types';

// MonsterEntity 依赖 Pixi，这里只验证生成算法，用轻量实体替代渲染对象
vi.mock('./Monster', () => {
  class MonsterEntity {
    id: string;
    text: string;
    type: string;
    x: number;
    y: number;
    speed: number;
    size: number;
    currentIndex = 0;
    isAlive = true;
    isLocked = false;
    createdAt = Date.now();
    errorCount = 0;
    evadeChance = 0;
    isEjecting = false;
    ejectionDirection = null;
    ejectionDistance = 0;

    constructor(
      id: string,
      text: string,
      type: string,
      x: number,
      y: number,
      speed: number,
      size: number
    ) {
      this.id = id;
      this.text = text;
      this.type = type;
      this.x = x;
      this.y = y;
      this.speed = speed;
      this.size = size;
    }
  }

  return { MonsterEntity };
});

import { MonsterGenerator } from './MonsterGenerator';

const CONFIG: MonsterSpawnConfig = {
  normalWeight: 40,
  attackerWeight: 20,
  evasiveWeight: 20,
  smartWeight: 20,
  minLength: 3,
  maxLength: 8,
  preferredLength: 5,
};

function parent(overrides: Partial<Monster> = {}): Monster {
  return {
    id: 'p-1',
    text: 'abc',
    type: 'NORMAL',
    x: 0,
    y: 0,
    speed: 100,
    size: 1,
    currentIndex: 0,
    isAlive: false,
    isLocked: false,
    createdAt: 0,
    eliminatedAt: 1000,
    errorCount: 0,
    evadeChance: 0,
    isEjecting: false,
    ejectionDirection: null,
    ejectionDistance: 0,
    ejectionTargetDistance: 0,
    ...overrides,
  };
}

function weak(char: string, errorCount = 9): CharacterStat {
  return { char, correctCount: 0, errorCount, accuracy: 0, lastUsed: 0 };
}

beforeEach(() => {
  vi.useFakeTimers();
  vi.setSystemTime(10000);
});

afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
});

describe('game/MonsterGenerator 类型与文本', () => {
  it('按权重区间生成四种怪兽类型，并套用类型速度与大小', () => {
    const generator = new MonsterGenerator(CONFIG, ['a']);

    vi.spyOn(Math, 'random').mockReturnValueOnce(0.1).mockReturnValue(0);
    const normal = generator.generate(300, 100);

    vi.spyOn(Math, 'random').mockReturnValueOnce(0.45).mockReturnValue(0);
    const attacker = generator.generate(300, 100);

    vi.spyOn(Math, 'random').mockReturnValueOnce(0.65).mockReturnValue(0);
    const evasive = generator.generate(300, 100);

    vi.spyOn(Math, 'random').mockReturnValueOnce(0.85).mockReturnValue(0);
    const smart = generator.generate(300, 100);

    expect(normal).toMatchObject({ type: 'NORMAL', text: 'aaa', speed: 100, size: 1 });
    expect(attacker).toMatchObject({ type: 'ATTACKER', text: 'aaaaa', speed: 80, size: 1.5 });
    expect(evasive).toMatchObject({ type: 'EVASIVE', text: 'aaaaa', speed: 120, size: 0.8 });
    expect(smart).toMatchObject({ type: 'SMART', text: 'aaaaa', speed: 100, size: 1.2 });
  });

  it('生成位置与自增 id 稳定', () => {
    const generator = new MonsterGenerator(CONFIG, ['a']);
    vi.spyOn(Math, 'random').mockReturnValue(0);

    const first = generator.generate(400, 100);
    const second = generator.generate(400, 100);

    expect(first).toMatchObject({ id: 'monster-0', x: 50, y: -50 });
    expect(second.id).toBe('monster-1');
    expect(first.x).toBeGreaterThanOrEqual(50);
    expect(first.x).toBeLessThanOrEqual(350);
  });

  it('空字符池回退为等长英文单词', () => {
    const generator = new MonsterGenerator(CONFIG, []);
    vi.spyOn(Math, 'random').mockReturnValueOnce(0.1).mockReturnValue(0);

    const monster = generator.generate(300, 100);

    expect(monster.type).toBe('NORMAL');
    expect(monster.text).toBe('the');
  });

  it('更新字符池后按新池取字符', () => {
    const generator = new MonsterGenerator(CONFIG, ['a']);
    generator.updateCharacterPool(['x', 'y']);

    vi.spyOn(Math, 'random').mockReturnValueOnce(0.1).mockReturnValue(0);
    expect(generator.generate(300, 100).text).toBe('xxx');
  });

  it('偏好长度会被 min/max 钳制', () => {
    const longer = new MonsterGenerator({ ...CONFIG, preferredLength: 9 }, ['a']);
    vi.spyOn(Math, 'random').mockReturnValueOnce(0.65).mockReturnValue(0);
    expect(longer.generate(300, 100).text).toHaveLength(8);

    const shorter = new MonsterGenerator({ ...CONFIG, preferredLength: 1 }, ['a']);
    vi.spyOn(Math, 'random').mockReturnValueOnce(0.65).mockReturnValue(0);
    expect(shorter.generate(300, 100).text).toHaveLength(3);
  });

  it('calculateSize 覆盖四种类型', () => {
    const generator = new MonsterGenerator(CONFIG, ['a']);

    expect(generator.calculateSize('NORMAL')).toBe(1);
    expect(generator.calculateSize('ATTACKER')).toBe(1.5);
    expect(generator.calculateSize('EVASIVE')).toBe(0.8);
    expect(generator.calculateSize('SMART')).toBe(1.2);
  });

  it('updateConfig 只覆盖传入字段', () => {
    const generator = new MonsterGenerator(CONFIG, ['a']);
    generator.updateConfig({ preferredLength: 4 });

    vi.spyOn(Math, 'random').mockReturnValueOnce(0.65).mockReturnValue(0);
    expect(generator.generate(300, 100).text).toHaveLength(4);
  });
});

describe('game/MonsterGenerator 进化与变异', () => {
  it('只把已消灭的怪兽纳入进化历史', () => {
    const generator = new MonsterGenerator(CONFIG, ['a']);
    generator.updateEvolutionHistory([
      parent({ id: 'alive', text: 'zzz', isAlive: true, eliminatedAt: undefined }),
      parent({ id: 'dead', text: 'abc', isAlive: false, eliminatedAt: 1000 }),
    ]);

    // 若存活怪兽被错误纳入，其适应度更高，重组结果会含 z
    vi.spyOn(Math, 'random').mockReturnValueOnce(0.1).mockReturnValue(0);
    expect(generator.generate(300, 100).text).toBe('aaa');
  });

  it('进化路径按父本切片重组出目标长度', () => {
    const generator = new MonsterGenerator(CONFIG, ['q']);
    generator.updateEvolutionHistory([parent({ text: 'abcdef' })]);

    vi.spyOn(Math, 'random').mockReturnValueOnce(0.1).mockReturnValue(0);
    const monster = generator.generate(300, 100);

    expect(monster.text).toHaveLength(3);
    expect(monster.text).toMatch(/^[a-f]{3}$/);
  });

  it('命中变异概率时用易错字符替换', () => {
    const generator = new MonsterGenerator(CONFIG, ['a']);
    generator.updateEvolutionHistory([parent({ text: 'abc' })]);
    generator.updateWeakCharacters([weak('z')]);

    vi.spyOn(Math, 'random').mockReturnValueOnce(0.1).mockReturnValue(0);
    expect(generator.generate(300, 100).text).toBe('zaa');
  });

  it('进化历史超过 100 条时只保留最近 100 条', () => {
    const generator = new MonsterGenerator(CONFIG, ['a']);
    // 首条文本含 z，若未被裁掉会进入重组结果；其余均为 a-f 片段
    generator.updateEvolutionHistory([parent({ id: 'oldest', text: 'zzz' })]);
    generator.updateEvolutionHistory(
      Array.from({ length: 100 }, (_, index) => parent({ id: `recent-${index}`, text: 'abc' }))
    );

    vi.spyOn(Math, 'random').mockReturnValue(0);
    const monster = generator.generate(300, 100);

    expect(monster.text).toHaveLength(3);
    expect(monster.text).toMatch(/^[a-f]{3}$/);
  });

  it('updateWeakCharacters 按错误率取前 10，变异只使用该子集', () => {
    const generator = new MonsterGenerator(CONFIG, ['a']);
    generator.updateEvolutionHistory([parent({ text: 'abc' })]);
    // 前 10 个高错误率字符（含 0/0 的安全除法分支）排在低错误率字符之前
    generator.updateWeakCharacters([
      ...'uvwxyzabcd'.split('').map((char) => weak(char, 100)),
      weak('e', 1),
      weak('f', 0),
    ]);

    vi.spyOn(Math, 'random').mockReturnValue(0);
    expect(generator.generate(300, 100).text).toBe('uaa');
  });

  it('calculateSpeed 对未知类型回退基础速度', () => {
    const generator = new MonsterGenerator(CONFIG, ['a']);
    const accessor = generator as unknown as {
      calculateSpeed(baseSpeed: number, type: string): number;
    };

    expect(accessor.calculateSpeed(100, 'UNKNOWN')).toBe(100);
  });
});
