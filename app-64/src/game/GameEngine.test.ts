import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { GameEngine } from './GameEngine';
import type { AdaptiveConfig, GameConfig, GameEvent, MonsterSpawnConfig } from './types';

const GAME_CONFIG: GameConfig = {
  mode: 'ENDLESS',
  canvasWidth: 800,
  canvasHeight: 600,
  playerY: 500,
  baseSpeed: 100,
  spawnInterval: 1000,
  maxMonsters: 5,
  roundDuration: 30000,
  enableSound: false,
};

const ADAPTIVE_CONFIG: AdaptiveConfig = {
  targetAccuracy: 90,
  speedAdjustThreshold: 5,
  difficultyAdjustInterval: 1000,
  minSpeed: 50,
  maxSpeed: 200,
  minMonsters: 3,
  maxMonsters: 8,
};

const SPAWN_CONFIG: MonsterSpawnConfig = {
  normalWeight: 40,
  attackerWeight: 20,
  evasiveWeight: 20,
  smartWeight: 20,
  minLength: 3,
  maxLength: 6,
  preferredLength: 4,
};

let now = 0;
let frameCallback: ((time: number) => void) | null = null;
let nextFrameId = 1;

function keyEvent(key: string): KeyboardEvent {
  return {
    key,
    ctrlKey: false,
    altKey: false,
    metaKey: false,
    shiftKey: false,
    preventDefault: vi.fn(),
  } as unknown as KeyboardEvent;
}

function frame(delta = 16): void {
  now += delta;
  frameCallback?.(now);
}

function buildEngine(
  overrides: Partial<GameConfig> = {},
  pool: string[] = ['a', 'b'],
  initialRoundMonsters?: Array<{ targetStr?: string; monsterType?: string; speed?: number }>
): GameEngine {
  return new GameEngine(
    { ...GAME_CONFIG, ...overrides },
    ADAPTIVE_CONFIG,
    SPAWN_CONFIG,
    pool,
    initialRoundMonsters
  );
}

beforeEach(() => {
  vi.useFakeTimers();
  vi.setSystemTime(new Date('2026-12-11T10:00:00'));
  now = 0;
  nextFrameId = 1;
  frameCallback = null;
  vi.spyOn(performance, 'now').mockImplementation(() => now);
  vi.stubGlobal('requestAnimationFrame', vi.fn((callback: (time: number) => void) => {
    frameCallback = callback;
    return nextFrameId++;
  }));
  vi.stubGlobal('cancelAnimationFrame', vi.fn());
});

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe('game/GameEngine 生命周期', () => {
  it('初始为 READY，开始后进入 PLAYING 并生成三只初始怪兽', () => {
    const engine = buildEngine();
    expect(engine.getState()).toBe('READY');
    expect(engine.getPlayer()).toMatchObject({ x: 400, y: 500, isAlive: true });

    engine.start();

    expect(engine.getState()).toBe('PLAYING');
    expect(engine.getMonsters()).toHaveLength(3);
    expect(engine.getStats().startTime).toBe(Date.now());
    expect(requestAnimationFrame).toHaveBeenCalled();
  });

  it('重复开始、错误状态下暂停/恢复均被忽略', () => {
    const engine = buildEngine();
    engine.start();
    engine.start();
    expect(engine.getMonsters()).toHaveLength(3);

    engine.pause();
    expect(engine.getState()).toBe('PAUSED');
    engine.pause();
    expect(engine.getState()).toBe('PAUSED');

    engine.resume();
    expect(engine.getState()).toBe('PLAYING');
    engine.resume();
    expect(engine.getState()).toBe('PLAYING');
  });

  it('暂停后帧回调不再推进，恢复后继续调度', () => {
    const engine = buildEngine();
    engine.start();
    const before = engine.getStats().currentTime;

    engine.pause();
    vi.advanceTimersByTime(500);
    frame(16);

    expect(engine.getStats().currentTime).toBe(before);
    expect(cancelAnimationFrame).toHaveBeenCalledWith(1);

    engine.resume();
    expect(requestAnimationFrame).toHaveBeenCalledTimes(2);
  });

  it('销毁清空怪兽与事件、取消动画帧', () => {
    const engine = buildEngine();
    const listener = vi.fn();
    engine.addEventListener(listener);
    engine.start();

    engine.destroy();

    expect(engine.getMonsters()).toEqual([]);
    expect(cancelAnimationFrame).toHaveBeenCalledWith(1);
  });

  it('非 PLAYING 状态忽略键盘输入', () => {
    const engine = buildEngine();
    engine.handleKeyDown(keyEvent('a'));
    expect(engine.getStats().totalChars).toBe(0);
  });
});

describe('game/GameEngine 生成与轮次', () => {
  it('按生成间隔补怪，达到上限后停止', () => {
    const engine = buildEngine();
    const events: GameEvent[] = [];
    engine.addEventListener((event) => events.push(event));
    engine.start();

    vi.advanceTimersByTime(1000);
    frame();
    expect(engine.getMonsters()).toHaveLength(4);

    vi.advanceTimersByTime(1000);
    frame();
    expect(engine.getMonsters()).toHaveLength(5);

    vi.advanceTimersByTime(1000);
    frame();
    expect(engine.getMonsters()).toHaveLength(5);
    expect(events.filter((event) => event.type === 'MONSTER_SPAWNED')).toHaveLength(2);
  });

  it('后端下发的本轮怪物按文案与类型生成', () => {
    const engine = buildEngine({ maxMonsters: 1 }, ['a'], [
      { targetStr: ' hi ', monsterType: 'SMART', speed: 90 },
    ]);

    engine.start();

    const [monster] = engine.getMonsters();
    expect(monster.text).toBe('hi');
    expect(monster.type).toBe('SMART');
    expect(monster.speed).toBe(90);
  });

  it('本轮怪物全部消灭后触发 ROUND_COMPLETE 并进入下一轮', () => {
    const engine = buildEngine({ maxMonsters: 3 }, ['a'], [
      { targetStr: 'a' },
      { targetStr: 'b' },
      { targetStr: 'c' },
    ]);
    const events: GameEvent[] = [];
    engine.addEventListener((event) => events.push(event));
    engine.start();

    engine.handleKeyDown(keyEvent('a'));
    engine.handleKeyDown(keyEvent('b'));
    engine.handleKeyDown(keyEvent('c'));
    frame();

    const roundComplete = events.find((event) => event.type === 'ROUND_COMPLETE');
    expect(roundComplete).toBeDefined();
    expect(engine.getStats().round).toBe(2);
  });
});

describe('game/GameEngine 结算与统计', () => {
  it('正确/错误输入累计统计与连击，消灭后计分并记录历史', () => {
    const engine = buildEngine({ maxMonsters: 1 }, ['a'], [{ targetStr: 'ab' }]);
    engine.start();

    engine.handleKeyDown(keyEvent('a'));
    engine.handleKeyDown(keyEvent('x'));
    engine.handleKeyDown(keyEvent('x'));
    expect(engine.getStats()).toMatchObject({ correctChars: 1, errorChars: 2, currentStreak: 0 });

    engine.handleKeyDown(keyEvent('b'));

    const stats = engine.getStats();
    expect(stats.correctChars).toBe(2);
    expect(stats.totalChars).toBe(4);
    expect(stats.monstersKilled).toBe(1);
    expect(stats.score).toBeGreaterThan(0);
    expect(stats.longestStreak).toBe(1);

    const history = engine.getMonsterHistory();
    expect(history).toHaveLength(1);
    expect(history[0]).toMatchObject({ targetStr: 'ab', result: 'KILLED', spawnWave: 1 });
    expect(engine.getKeyConfusions()[0]).toEqual({ expectedChar: 'b', typedChar: 'x', count: 2 });
  });

  it('回避型怪兽吞掉输入并记录 EVADED，不计分', () => {
    const engine = buildEngine({ maxMonsters: 1 }, ['a'], [
      { targetStr: 'a', monsterType: 'EVASIVE' },
    ]);
    engine.start();
    vi.spyOn(Math, 'random').mockReturnValue(0.1);

    engine.handleKeyDown(keyEvent('a'));

    expect(engine.getStats().score).toBe(0);
    expect(engine.getStats().monstersKilled).toBe(0);
    expect(engine.getMonsterHistory()[0]).toMatchObject({ result: 'EVADED', destroyCostTime: null });
  });

  it('进度优先按锁定怪兽游标计算，否则按已消灭比例', () => {
    const engine = buildEngine({ maxMonsters: 1 }, ['a'], [{ targetStr: 'ab' }]);
    expect(engine.getProgress01()).toBe(0);

    engine.start();
    expect(engine.getProgress01()).toBe(0);

    engine.handleKeyDown(keyEvent('a'));
    expect(engine.getProgress01()).toBeCloseTo(0.5);

    engine.handleKeyDown(keyEvent('b'));
    expect(engine.getProgress01()).toBe(1);
  });

  it('应用下一轮参数直写自适应系统', () => {
    const engine = buildEngine();
    engine.applyAdjustParam(120, 5);

    expect(engine.getAdaptiveSystem().getCurrentSpeed()).toBe(120);
    expect(engine.getAdaptiveSystem().getCurrentMaxMonsters()).toBe(5);
  });
});

describe('game/GameEngine 怪兽行为与边界', () => {
  it('本轮怪物缺少有效文案时回退生成器', () => {
    const engine = buildEngine({ maxMonsters: 1 }, ['a'], [{ targetStr: '   ' }]);
    engine.start();

    const [monster] = engine.getMonsters();
    expect(monster.text.trim()).not.toBe('');
  });

  it('setRoundMonsters 覆盖后续轮次，队列非空时 applyAdjustParam 不改本轮总数', () => {
    const engine = buildEngine({ maxMonsters: 1 }, ['a', 'z'], [{ targetStr: 'aa' }]);
    const events: GameEvent[] = [];
    engine.addEventListener((event) => events.push(event));
    engine.start();

    engine.setRoundMonsters([{ targetStr: 'zz' }, { targetStr: 'yy' }]);
    engine.applyAdjustParam(120, 9);
    expect(engine.getAdaptiveSystem().getCurrentSpeed()).toBe(120);

    engine.handleKeyDown(keyEvent('a'));
    engine.handleKeyDown(keyEvent('a'));
    frame();
    expect(events.some((event) => event.type === 'ROUND_COMPLETE')).toBe(false);

    vi.advanceTimersByTime(1000);
    frame();
    expect(engine.getMonsters().some((monster) => monster.text === 'zz')).toBe(true);

    engine.handleKeyDown(keyEvent('z'));
    engine.handleKeyDown(keyEvent('z'));
    frame();
    expect(engine.getStats().round).toBe(2);
  });

  it('ATTACKER 定时分裂与爆发小怪，空字符池回退默认字符', () => {
    vi.spyOn(Math, 'random').mockReturnValue(0.5);
    const engine = buildEngine({ maxMonsters: 1 }, [], [
      { targetStr: 'a', monsterType: 'ATTACKER' },
    ]);
    engine.start();
    expect(engine.getMonsters()).toHaveLength(1);

    vi.advanceTimersByTime(5000);
    frame();
    expect(engine.getMonsters().length).toBeGreaterThanOrEqual(2);

    vi.advanceTimersByTime(10000);
    frame();
    expect(engine.getMonsters().length).toBeGreaterThanOrEqual(10);
    const minions = engine.getMonsters().filter((monster) => monster.type === 'NORMAL');
    expect(minions.every((monster) => monster.isRoundMonster === false)).toBe(true);
  });

  it('怪兽重叠时互相推开并限制在画布内', () => {
    vi.spyOn(Math, 'random').mockReturnValue(0);
    const engine = buildEngine({ maxMonsters: 2 }, ['a'], [
      { targetStr: 'a' },
      { targetStr: 'b' },
    ]);
    engine.start();
    const [first, second] = engine.getMonsters();
    first.x = 50;
    first.y = 50;
    second.x = 50;
    second.y = 50;

    frame();

    expect(engine.getMonsters()).toHaveLength(2);
    for (const monster of engine.getMonsters()) {
      expect(monster.x).toBeGreaterThanOrEqual(50);
      expect(monster.x).toBeLessThanOrEqual(750);
      expect(monster.y).toBeGreaterThanOrEqual(50);
      expect(monster.y).toBeLessThanOrEqual(550);
    }
  });

  it('生成位置冲突时重试后仍放入怪兽', () => {
    vi.spyOn(Math, 'random').mockReturnValue(0);
    const engine = buildEngine({ baseSpeed: 1 });
    engine.start();
    const existing = engine.getMonsters()[0];
    existing.x = 50;
    existing.y = -50;

    vi.advanceTimersByTime(1000);
    frame();

    expect(engine.getMonsters()).toHaveLength(4);
    expect(engine.getMonsters()[3].x).toBe(50);
  });

  it('SMART 怪兽吸引附近普通怪兽，远处的不受影响', () => {
    const engine = buildEngine({ maxMonsters: 3, baseSpeed: 1 }, ['a'], [
      { targetStr: 's', monsterType: 'SMART' },
      { targetStr: 'n1', monsterType: 'NORMAL' },
      { targetStr: 'n2', monsterType: 'NORMAL' },
    ]);
    engine.start();
    const [smart, left, right] = engine.getMonsters();
    smart.x = 400;
    smart.y = -100;
    left.x = 480;
    left.y = -100;
    right.x = 320;
    right.y = -100;

    frame();

    expect(left.x).toBeLessThan(480);
    expect(right.x).toBeGreaterThan(320);
  });

  it('键盘释放、移除监听与只读访问器可用', () => {
    const engine = buildEngine();
    const listener = vi.fn();
    engine.addEventListener(listener);
    engine.removeEventListener(listener);
    engine.start();

    engine.handleKeyUp(keyEvent('Shift'));
    engine.handleKeyDown(keyEvent('Shift'));

    expect(engine.getInputHandler()).toBeDefined();
    expect(Array.isArray(engine.getCharacterStats())).toBe(true);
    expect(listener).not.toHaveBeenCalled();
  });
});

describe('game/GameEngine 结束条件', () => {
  it('怪兽碰到玩家立即结束游戏', () => {
    const engine = buildEngine();
    const events: GameEvent[] = [];
    engine.addEventListener((event) => events.push(event));
    engine.start();

    const monster = engine.getMonsters()[0];
    monster.x = engine.getPlayer().x;
    monster.y = engine.getPlayer().y;
    frame();

    expect(engine.getState()).toBe('GAME_OVER');
    expect(engine.getPlayer().isAlive).toBe(false);
    expect(events.some((event) => event.type === 'GAME_OVER')).toBe(true);
  });

  it('限时模式倒计时归零后结束', () => {
    const engine = buildEngine({ mode: 'TIMED', timeLimitSeconds: 1 });
    engine.start();

    vi.advanceTimersByTime(1100);
    frame();

    expect(engine.getStats().timeRemaining).toBe(0);
    expect(engine.getState()).toBe('GAME_OVER');
  });

  it('生存模式每 30 秒提升一次速度倍率', () => {
    const engine = buildEngine({ mode: 'SURVIVAL' });
    engine.start();

    vi.advanceTimersByTime(30000);
    frame();

    expect(engine.getAdaptiveSystem().getCurrentSpeed()).toBeCloseTo(110);
    expect(engine.getStats().survivalTime).toBeGreaterThanOrEqual(30);
  });
});
