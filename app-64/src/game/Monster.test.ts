import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MonsterEntity } from './Monster';

beforeEach(() => {
  vi.useFakeTimers();
  vi.setSystemTime(new Date('2026-12-11T10:00:00'));
});

afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
});

describe('game/Monster 初始化', () => {
  it('按类型初始化回避率、激射状态与出怪计时', () => {
    const normal = new MonsterEntity('m1', 'abc', 'NORMAL', 0, 0, 100);
    const evasive = new MonsterEntity('m2', 'abc', 'EVASIVE', 0, 0, 100);
    const attacker = new MonsterEntity('m3', 'abc', 'ATTACKER', 0, 0, 100);

    expect(normal).toMatchObject({
      currentIndex: 0,
      isAlive: true,
      isLocked: false,
      errorCount: 0,
      evadeChance: 0,
      isRoundMonster: true,
      isEjecting: false,
      ejectionDirection: null,
    });
    expect(evasive.evadeChance).toBe(0.3);
    expect(attacker.lastSpawnTime).toBe(Date.now());
    expect(attacker.lastBurstTime).toBe(Date.now());
    expect(normal.lastSpawnTime).toBeUndefined();
  });

  it('保存进化溯源参数', () => {
    const monster = new MonsterEntity(
      'm1',
      'abc',
      'SMART',
      0,
      0,
      100,
      1.2,
      'plan-1',
      11,
      22,
      2,
      0.05,
      '1,2',
      'xy'
    );

    expect(monster).toMatchObject({
      planKey: 'plan-1',
      parentAttemptAId: 11,
      parentAttemptBId: 22,
      crossoverPoint: 2,
      mutationRate: 0.05,
      mutationPositions: '1,2',
      mutationChars: 'xy',
    });
  });
});

describe('game/Monster 移动', () => {
  it('按速度向玩家移动，贴近后停止避免抖动', () => {
    const monster = new MonsterEntity('m1', 'abc', 'NORMAL', 0, 0, 60);

    monster.update(16.67, 60, 0);
    expect(monster.x).toBeCloseTo(60);
    expect(monster.y).toBeCloseTo(0);

    monster.update(16.67, 63, 0);
    expect(monster.x).toBeCloseTo(60);
  });

  it('已消灭的怪兽不再移动', () => {
    const monster = new MonsterEntity('m1', 'a', 'NORMAL', 0, 0, 60);
    monster.isLocked = true;
    monster.handleInput('a');

    monster.update(16.67, 100, 0);

    expect(monster.x).toBe(0);
  });

  it('激射阶段沿指定方向移动，达到距离后结束', () => {
    const monster = new MonsterEntity('m1', 'abc', 'NORMAL', 0, 0, 100);
    monster.setEjection({ x: 1, y: 0 }, 400);

    monster.update(16.67, 0, 0);
    expect(monster.x).toBeCloseTo(300);
    expect(monster.isEjecting).toBe(true);

    monster.update(16.67, 0, 0);
    expect(monster.x).toBeCloseTo(600);
    expect(monster.isEjecting).toBe(false);
    expect(monster.ejectionDirection).toBeNull();
  });
});

describe('game/Monster 输入与得分', () => {
  it('未锁定或已消灭时不接受输入', () => {
    const monster = new MonsterEntity('m1', 'abc', 'NORMAL', 0, 0, 100);

    expect(monster.handleInput('a')).toBe(false);
    expect(monster.currentIndex).toBe(0);
  });

  it('命中推进游标，错误累计次数，打完标记消灭', () => {
    const monster = new MonsterEntity('m1', 'ab', 'NORMAL', 0, 0, 100);
    monster.isLocked = true;

    expect(monster.handleInput('x')).toBe(false);
    expect(monster.errorCount).toBe(1);

    expect(monster.handleInput('a')).toBe(true);
    expect(monster.getTypedText()).toBe('a');
    expect(monster.getRemainingText()).toBe('b');

    vi.advanceTimersByTime(100);
    expect(monster.handleInput('b')).toBe(true);
    expect(monster.isAlive).toBe(false);
    expect(monster.eliminatedAt).toBe(Date.now());

    expect(monster.handleInput('c')).toBe(false);
  });

  it('回避型怪兽按概率吞掉输入，并且下一次输入重置标记', () => {
    const monster = new MonsterEntity('m1', 'a', 'EVASIVE', 0, 0, 100);
    monster.isLocked = true;
    vi.spyOn(Math, 'random').mockReturnValueOnce(0.1).mockReturnValueOnce(0.9);

    expect(monster.handleInput('a')).toBe(false);
    expect(monster.wasLastInputEvaded()).toBe(true);
    expect(monster.currentIndex).toBe(0);

    expect(monster.handleInput('a')).toBe(true);
    expect(monster.wasLastInputEvaded()).toBe(false);
  });

  it('得分综合长度、类型、时间与准确率', () => {
    const normal = new MonsterEntity('m1', 'abcd', 'NORMAL', 0, 0, 100);
    normal.isLocked = true;
    'abcd'.split('').forEach((char) => normal.handleInput(char));
    expect(normal.getScore()).toBe(8); // 4 * 1 * 2 * 1

    const attacker = new MonsterEntity('m2', 'abcd', 'ATTACKER', 0, 0, 100);
    attacker.isLocked = true;
    'abcd'.split('').forEach((char) => attacker.handleInput(char));
    expect(attacker.getScore()).toBe(24); // 4 * 3 * 2 * 1

    const slow = new MonsterEntity('m3', 'abcd', 'NORMAL', 0, 0, 100);
    slow.isLocked = true;
    vi.advanceTimersByTime(5000);
    'abcd'.split('').forEach((char) => slow.handleInput(char));
    expect(slow.getScore()).toBe(6); // 4 * 1 * 1.5 * 1

    const sloppy = new MonsterEntity('m4', 'abcd', 'NORMAL', 0, 0, 100);
    sloppy.isLocked = true;
    sloppy.handleInput('x');
    'abcd'.split('').forEach((char) => sloppy.handleInput(char));
    expect(sloppy.getScore()).toBe(6); // 4 * 1 * 2 * 0.8
  });
});

describe('game/Monster 碰撞与行为', () => {
  it('按体型与自定义半径判定与玩家碰撞', () => {
    const monster = new MonsterEntity('m1', 'abc', 'NORMAL', 0, 0, 100, 1);

    expect(monster.isCollidingWithPlayer(0, 40)).toBe(true);
    expect(monster.isCollidingWithPlayer(0, 60)).toBe(false);
    expect(monster.isCollidingWithPlayer(0, 40, 10)).toBe(false);
  });

  it('按双方体型加间距判定怪兽碰撞', () => {
    const first = new MonsterEntity('m1', 'abc', 'NORMAL', 0, 0, 100, 1);
    const second = new MonsterEntity('m2', 'abc', 'NORMAL', 45, 0, 100, 1);
    const third = new MonsterEntity('m3', 'abc', 'NORMAL', 55, 0, 100, 1);

    expect(first.isCollidingWithMonster(second)).toBe(true);
    expect(first.isCollidingWithMonster(third)).toBe(false);
  });

  it('推开向量按方向归一化，完全重叠时随机方向', () => {
    const first = new MonsterEntity('m1', 'abc', 'NORMAL', 0, 0, 100);
    const offset = new MonsterEntity('m2', 'abc', 'NORMAL', 3, 4, 100);
    const same = new MonsterEntity('m3', 'abc', 'NORMAL', 0, 0, 100);

    expect(first.getRepulsionVector(offset)).toEqual({ x: -0.6, y: -0.8 });

    vi.spyOn(Math, 'random').mockReturnValue(0);
    expect(first.getRepulsionVector(same)).toEqual({ x: 1, y: 0 });
  });

  it('攻击型每 5 秒产小怪、每 15 秒爆发一次', () => {
    const attacker = new MonsterEntity('m1', 'abc', 'ATTACKER', 0, 0, 100);
    const normal = new MonsterEntity('m2', 'abc', 'NORMAL', 0, 0, 100);

    expect(attacker.shouldSpawnMinion()).toBe(false);
    expect(normal.shouldSpawnMinion()).toBe(false);
    expect(normal.shouldBurst()).toBe(false);

    vi.advanceTimersByTime(5000);
    expect(attacker.shouldSpawnMinion()).toBe(true);
    expect(attacker.shouldSpawnMinion()).toBe(false);

    vi.advanceTimersByTime(15000);
    expect(attacker.shouldBurst()).toBe(true);
    expect(attacker.shouldBurst()).toBe(false);
  });

  it('toJSON 输出可序列化快照且不含内部标记', () => {
    const monster = new MonsterEntity('m1', 'abc', 'NORMAL', 1, 2, 100, 1.2);
    monster.isLocked = true;
    monster.handleInput('a');

    const snapshot = monster.toJSON();

    expect(snapshot).toMatchObject({ id: 'm1', text: 'abc', x: 1, y: 2, currentIndex: 1 });
    expect(snapshot).not.toHaveProperty('lastInputEvaded');
  });
});
