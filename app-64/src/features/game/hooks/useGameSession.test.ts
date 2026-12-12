// @vitest-environment jsdom
/**
 * useGameSession 单测：会话/轮次加载、引擎生命周期、事件提示、结算上传与暂停/重开。
 * 引擎与音效均以轻量替身注入，验证编排逻辑而不依赖 Canvas/PIXI。
 */
import { act, cleanup, renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const engineState = vi.hoisted(() => ({ instances: [] as Array<Record<string, any>> }));
const soundState = vi.hoisted(() => ({ instances: [] as Array<Record<string, any>> }));
const mocks = vi.hoisted(() => ({
  toast: vi.fn(),
  createGameSession: vi.fn(),
  getNextRound: vi.fn(),
  createGameRecord: vi.fn(),
  completeGameRound: vi.fn(),
}));

vi.mock('@/hooks/use-toast', () => ({ useToast: () => ({ toast: mocks.toast }) }));
vi.mock('@/services/game', () => ({
  createGameSession: mocks.createGameSession,
  getNextRound: mocks.getNextRound,
  createGameRecord: mocks.createGameRecord,
  completeGameRound: mocks.completeGameRound,
}));
vi.mock('@/game/GameEngine', () => ({
  GameEngine: class {
    listener: ((event: unknown) => void) | null = null;
    adjustCalls: Array<[number, number]> = [];
    roundMonsters: unknown[] = [];
    stats = {
      round: 1,
      score: 0,
      totalChars: 0,
      correctChars: 0,
      speed: 0,
      peakSpeed: 0,
      accuracy: 100,
      currentTime: 0,
      startTime: 0,
    };
    adaptive = { getCurrentSpeed: () => 1, getCurrentMaxMonsters: () => 5 };
    constructor() {
      engineState.instances.push(this);
    }
    addEventListener(listener: (event: unknown) => void) {
      this.listener = listener;
    }
    removeEventListener() {
      this.listener = null;
    }
    start() {}
    destroy() {}
    pause() {}
    resume() {}
    handleKeyDown = vi.fn();
    handleKeyUp = vi.fn();
    getStats = vi.fn(() => this.stats);
    getMonsterHistory = vi.fn(() => []);
    getCharacterStats = vi.fn(() => []);
    getKeyConfusions = vi.fn(() => []);
    getAdaptiveSystem = vi.fn(() => this.adaptive);
    applyAdjustParam = vi.fn((speed: number, count: number) => {
      this.adjustCalls.push([speed, count]);
    });
    setRoundMonsters = vi.fn((monsters: unknown[]) => {
      this.roundMonsters = monsters;
    });
  },
}));
vi.mock('@/game/SoundSystem', () => ({
  SoundSystem: class {
    playHit = vi.fn();
    playKill = vi.fn();
    playEvade = vi.fn();
    playError = vi.fn();
    playRoundComplete = vi.fn();
    playGameOver = vi.fn();
    setEnabled = vi.fn();
    destroy = vi.fn();
    constructor() {
      soundState.instances.push(this);
    }
  },
}));

import { useGameSession } from './useGameSession';
import type { Profile } from '@/types/database';
import type { GameConfig } from '@/types/game';

const user = { userId: 1, username: '我', nickname: null, avatar: '', role: 'user' } as Profile;

function configOf(patch: Partial<GameConfig> = {}): GameConfig {
  return {
    enableLowercase: true,
    enableUppercase: false,
    enableNumbers: false,
    enablePunctuation: false,
    enableOperators: false,
    enableSpecialChars: false,
    enableChinese: false,
    gameMode: 'endless',
    soundEnabled: true,
    ...patch,
  };
}

const finalStats = {
  round: 2,
  score: 120,
  totalChars: 40,
  correctChars: 38,
  speed: 60,
  peakSpeed: 80,
  accuracy: 95,
  currentTime: 61_000,
  startTime: 1000,
};

beforeEach(() => {
  engineState.instances.length = 0;
  soundState.instances.length = 0;
  Object.values(mocks).forEach((mock) => mock.mockReset());
  mocks.createGameSession.mockResolvedValue({ sessionId: 9 });
  mocks.getNextRound.mockResolvedValue({
    adjustParam: { monsterSpeed: 1.2, monsterCount: 5 },
    monsters: [
      {
        monsterKey: 'k1',
        targetStr: 'ab',
        speed: '1.2',
        monsterType: 'NORMAL',
        parentAttemptAId: null,
        parentAttemptBId: null,
        crossoverPoint: null,
        mutationRate: null,
        mutationPositions: null,
        mutationChars: null,
      },
    ],
    planVersion: 2,
  });
  mocks.createGameRecord.mockResolvedValue({ recordId: 33 });
  mocks.completeGameRound.mockResolvedValue(undefined);
});

afterEach(cleanup);

async function renderReady(config: GameConfig = configOf()) {
  const onAuthRequired = vi.fn();
  const hook = renderHook(() => useGameSession({ user, config, onAuthRequired }));
  await waitFor(() => expect(engineState.instances.length).toBe(1));
  return { ...hook, onAuthRequired };
}

describe('features/game/hooks useGameSession', () => {
  it('未登录时请求登录且不创建会话', () => {
    const onAuthRequired = vi.fn();
    const { result } = renderHook(() =>
      useGameSession({ user: null, config: configOf(), onAuthRequired })
    );
    expect(onAuthRequired).toHaveBeenCalled();
    expect(result.current.startParams).toBeNull();
    expect(mocks.createGameSession).not.toHaveBeenCalled();
  });

  it('加载首轮参数并创建引擎', async () => {
    const { result } = await renderReady();

    expect(mocks.createGameSession).toHaveBeenCalledWith('endless');
    expect(mocks.getNextRound).toHaveBeenCalledWith(1, 'endless', undefined, undefined, 9);
    await waitFor(() => expect(result.current.startParams).toMatchObject({ baseSpeed: 1.2, maxMonsters: 5 }));
    expect(result.current.gameEngine).toBe(engineState.instances[0]);
    expect(soundState.instances).toHaveLength(1);
  });

  it('首轮接口失败回退默认参数', async () => {
    mocks.createGameSession.mockRejectedValueOnce(new Error('offline'));
    const { result } = await renderReady();
    await waitFor(() => expect(result.current.startParams).toEqual({ baseSpeed: 0.8, maxMonsters: 8 }));
  });

  it('暂停、恢复、切换音效与重开', async () => {
    const { result } = await renderReady();
    const engine = engineState.instances[0];
    engine.pause = vi.fn();
    engine.resume = vi.fn();
    engine.destroy = vi.fn();

    act(() => result.current.pause());
    expect(result.current.gameState).toBe('PAUSED');
    expect(engine.pause).toHaveBeenCalled();

    act(() => result.current.resume());
    expect(result.current.gameState).toBe('PLAYING');
    expect(engine.resume).toHaveBeenCalled();

    expect(result.current.soundEnabled).toBe(true);
    act(() => result.current.toggleSound());
    expect(result.current.soundEnabled).toBe(false);
    expect(soundState.instances[0].setEnabled).toHaveBeenCalledWith(false);

    await act(async () => {
      result.current.restart();
    });
    await waitFor(() => expect(result.current.startParams).not.toBeNull());
    expect(engine.destroy).toHaveBeenCalled();
  });

  it('游戏结束后上传记录并展示结果', async () => {
    const { result } = await renderReady();
    const engine = engineState.instances[0];
    engine.getMonsterHistory.mockReturnValue([{ spawnWave: 1, totalCount: 2, inputErrorCount: 0 }]);
    engine.getCharacterStats.mockReturnValue([{ char: 'a', correctCount: 2, errorCount: 1 }]);
    engine.getKeyConfusions.mockReturnValue([{ expected: 'a', actual: 's', count: 1 }]);

    await act(async () => {
      engine.listener?.({ type: 'GAME_OVER', stats: finalStats });
    });

    expect(result.current.gameState).toBe('GAME_OVER');
    expect(mocks.createGameRecord).toHaveBeenCalledWith(
      expect.objectContaining({
        gameMode: 'endless',
        roundNum: 2,
        totalScore: 120,
        accuracyRatio: 0.95,
        gameDurationMs: 60_000,
        sessionId: 9,
        characterStatsUpdates: [
          { charValue: 'a', isCorrect: true },
          { charValue: 'a', isCorrect: true },
          { charValue: 'a', isCorrect: false },
        ],
      })
    );
    await waitFor(() => expect(result.current.uploadResult).toEqual({ recordId: 33 }));
    expect(mocks.toast).toHaveBeenCalledWith(expect.objectContaining({ title: '游戏记录已保存' }));

    await act(async () => {
      engine.listener?.({ type: 'GAME_OVER', stats: finalStats });
    });
    expect(mocks.createGameRecord).toHaveBeenCalledTimes(1);
  });

  it('结算上传失败提示且不写结果', async () => {
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    mocks.createGameRecord.mockRejectedValueOnce(new Error('network'));
    const { result } = await renderReady();

    await act(async () => {
      engineState.instances[0].listener?.({ type: 'GAME_OVER', stats: finalStats });
    });

    expect(mocks.toast).toHaveBeenCalledWith(expect.objectContaining({ title: '保存失败', variant: 'destructive' }));
    expect(result.current.uploadResult).toBeNull();
    errorSpy.mockRestore();
  });

  it('轮次完成结算并加载下一轮参数', async () => {
    const { result } = await renderReady();
    const engine = engineState.instances[0];
    mocks.getNextRound.mockResolvedValueOnce({
      adjustParam: { monsterSpeed: 1.5, monsterCount: 6 },
      monsters: [{ monsterKey: 'k2', targetStr: 'cd', monsterType: 'NORMAL' }],
      planVersion: 3,
    });

    await act(async () => {
      engine.listener?.({ type: 'ROUND_COMPLETE', round: 1, stats: { score: 10, accuracy: 98.6 } });
    });

    expect(mocks.completeGameRound).toHaveBeenCalledWith(1, 9, 2, expect.any(Array));
    expect(mocks.getNextRound).toHaveBeenLastCalledWith(2, 'endless', undefined, undefined, 9);
    await waitFor(() => expect(engine.applyAdjustParam).toHaveBeenCalledWith(1.5, 6));
    expect(engine.setRoundMonsters).toHaveBeenCalled();
    expect(result.current.gameState).toBe('PLAYING');
  });

  it('缺少会话版本时轮次结算失败提示', async () => {
    mocks.createGameSession.mockRejectedValueOnce(new Error('offline'));
    const { result } = await renderReady();
    await waitFor(() => expect(result.current.startParams).toEqual({ baseSpeed: 0.8, maxMonsters: 8 }));

    await act(async () => {
      engineState.instances[0].listener?.({ type: 'ROUND_COMPLETE', round: 1, stats: { score: 0, accuracy: 100 } });
    });
    await waitFor(() =>
      expect(mocks.toast).toHaveBeenCalledWith(expect.objectContaining({ title: '轮次结算失败' }))
    );
  });

  it('输入与怪物事件驱动音效、提示与最近反馈', async () => {
    const { result } = await renderReady();
    const engine = engineState.instances[0];
    const sound = soundState.instances[0];

    act(() => engine.listener?.({ type: 'MONSTER_HIT' }));
    act(() => engine.listener?.({ type: 'MONSTER_KILLED', score: 10 }));
    act(() => engine.listener?.({ type: 'MONSTER_EVADED' }));
    act(() => engine.listener?.({ type: 'INPUT_ERROR', char: 'x', expected: 'a' }));
    act(() => engine.listener?.({ type: 'INPUT_CORRECT', char: 'a' }));
    act(() => engine.listener?.({ type: 'DIFFICULTY_ADJUSTED', newSpeed: 1.4, newMaxMonsters: 6 }));

    expect(sound.playHit).toHaveBeenCalled();
    expect(sound.playKill).toHaveBeenCalled();
    expect(sound.playEvade).toHaveBeenCalled();
    expect(sound.playError).toHaveBeenCalled();
    expect(result.current.lastError).toMatchObject({ input: 'x', expected: 'a' });
    expect(result.current.lastCorrect).toMatchObject({ char: 'a' });
    expect(mocks.toast).toHaveBeenCalledWith(expect.objectContaining({ title: '消灭怪兽！' }));
    expect(mocks.toast).toHaveBeenCalledWith(expect.objectContaining({ title: '难度调整' }));
  });

  it('键盘事件转发给引擎', async () => {
    await renderReady();
    const engine = engineState.instances[0];

    act(() => {
      window.dispatchEvent(new KeyboardEvent('keydown', { key: 'a' }));
      window.dispatchEvent(new KeyboardEvent('keyup', { key: 'a' }));
    });
    expect(engine.handleKeyDown).toHaveBeenCalled();
    expect(engine.handleKeyUp).toHaveBeenCalled();
  });
});
