import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

// 用轻量假音频上下文验证音效参数与生命周期，不依赖真实 Web Audio
class MockAudioParam {
  value = 0;
  setValueAtTime = vi.fn();
  exponentialRampToValueAtTime = vi.fn();
}

class MockOscillator {
  type = 'sine';
  frequency = new MockAudioParam();
  connect = vi.fn();
  start = vi.fn();
  stop = vi.fn();
}

class MockGainNode {
  gain = new MockAudioParam();
  connect = vi.fn();
}

class MockAudioContext {
  static instances: MockAudioContext[] = [];
  static throwOnCreate = false;

  currentTime = 1;
  destination = {};
  oscillators: MockOscillator[] = [];
  gains: MockGainNode[] = [];
  createOscillator = vi.fn(() => {
    const oscillator = new MockOscillator();
    this.oscillators.push(oscillator);
    return oscillator;
  });
  createGain = vi.fn(() => {
    const gain = new MockGainNode();
    this.gains.push(gain);
    return gain;
  });
  close = vi.fn();

  constructor() {
    if (MockAudioContext.throwOnCreate) throw new Error('audio blocked');
    MockAudioContext.instances.push(this);
  }
}

import { SoundSystem } from './SoundSystem';

function useAudioContext(): void {
  vi.stubGlobal('window', { AudioContext: MockAudioContext });
}

beforeEach(() => {
  MockAudioContext.instances = [];
  MockAudioContext.throwOnCreate = false;
  useAudioContext();
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe('game/SoundSystem 初始化', () => {
  it('启用时创建音频上下文，禁用时不创建', () => {
    new SoundSystem(true);
    expect(MockAudioContext.instances).toHaveLength(1);

    new SoundSystem(false);
    expect(MockAudioContext.instances).toHaveLength(1);
  });

  it('上下文创建失败时自动禁用并记录错误', () => {
    MockAudioContext.throwOnCreate = true;
    const consoleError = vi.spyOn(console, 'error').mockImplementation(() => undefined);

    const system = new SoundSystem(true);

    expect(system.isEnabled()).toBe(false);
    expect(consoleError).toHaveBeenCalled();
  });

  it('兼容 webkitAudioContext 前缀', () => {
    vi.stubGlobal('window', { webkitAudioContext: MockAudioContext });

    new SoundSystem(true);

    expect(MockAudioContext.instances).toHaveLength(1);
  });
});

describe('game/SoundSystem 音效参数', () => {
  it('命中音效使用 800Hz 正弦波', () => {
    const system = new SoundSystem(true, 0.5);
    const ctx = MockAudioContext.instances[0];

    system.playHit();

    expect(ctx.oscillators[0]).toMatchObject({ type: 'sine' });
    expect(ctx.oscillators[0].frequency.value).toBe(800);
    expect(ctx.gains[0].gain.setValueAtTime).toHaveBeenCalledWith(0.15, 1);
    expect(ctx.oscillators[0].start).toHaveBeenCalledWith(1);
    expect(ctx.oscillators[0].stop).toHaveBeenCalledWith(1.1);
  });

  it('消灭音效从 600Hz 上扬到 1200Hz 方波', () => {
    const system = new SoundSystem(true, 0.5);
    const ctx = MockAudioContext.instances[0];

    system.playKill();

    expect(ctx.oscillators[0].type).toBe('square');
    expect(ctx.oscillators[0].frequency.setValueAtTime).toHaveBeenCalledWith(600, 1);
    expect(ctx.oscillators[0].frequency.exponentialRampToValueAtTime).toHaveBeenCalledWith(1200, 1.2);
  });

  it('错误音效使用 200Hz 锯齿波', () => {
    const system = new SoundSystem(true, 0.5);
    const ctx = MockAudioContext.instances[0];

    system.playError();

    expect(ctx.oscillators[0].type).toBe('sawtooth');
    expect(ctx.oscillators[0].frequency.value).toBe(200);
  });

  it('回避音效从 1000Hz 下滑到 500Hz 三角波', () => {
    const system = new SoundSystem(true, 0.5);
    const ctx = MockAudioContext.instances[0];

    system.playEvade();

    expect(ctx.oscillators[0].type).toBe('triangle');
    expect(ctx.oscillators[0].frequency.exponentialRampToValueAtTime).toHaveBeenCalledWith(500, 1.1);
  });

  it('游戏结束音效按 0.15s 间隔播放四段下降音', () => {
    const system = new SoundSystem(true, 0.5);
    const ctx = MockAudioContext.instances[0];

    system.playGameOver();

    expect(ctx.oscillators).toHaveLength(4);
    expect(ctx.oscillators.map((item) => item.frequency.value)).toEqual([800, 600, 400, 200]);
    expect(ctx.oscillators[3].start).toHaveBeenCalledWith(1.45);
  });

  it('轮次完成音效按 0.1s 间隔播放四段上升音', () => {
    const system = new SoundSystem(true, 0.5);
    const ctx = MockAudioContext.instances[0];

    system.playRoundComplete();

    expect(ctx.oscillators).toHaveLength(4);
    expect(ctx.oscillators.map((item) => item.frequency.value)).toEqual([400, 500, 600, 800]);
    expect(ctx.oscillators[3].start).toHaveBeenCalledWith(1.3);
  });

  it('连击音调随连击数升高且封顶 1200Hz', () => {
    const system = new SoundSystem(true, 0.5);
    const ctx = MockAudioContext.instances[0];

    system.playStreak(2);
    system.playStreak(20);

    expect(ctx.oscillators[0].frequency.value).toBe(700);
    expect(ctx.oscillators[1].frequency.value).toBe(1200);
  });
});

describe('game/SoundSystem 开关与生命周期', () => {
  it('音量被钳制在 0–1，并作用于后续音效', () => {
    const system = new SoundSystem(true, 0.5);
    const ctx = MockAudioContext.instances[0];

    system.setVolume(2);
    system.playHit();
    expect(ctx.gains[0].gain.setValueAtTime).toHaveBeenCalledWith(0.3, 1);

    system.setVolume(-1);
    system.playHit();
    expect(ctx.gains[1].gain.setValueAtTime).toHaveBeenCalledWith(0, 1);
  });

  it('禁用后不再发声，重新启用复用已有上下文', () => {
    const system = new SoundSystem(true, 0.5);
    const ctx = MockAudioContext.instances[0];

    system.setEnabled(false);
    system.playHit();
    expect(ctx.createOscillator).not.toHaveBeenCalled();

    system.setEnabled(true);
    expect(MockAudioContext.instances).toHaveLength(1);
    system.playHit();
    expect(ctx.createOscillator).toHaveBeenCalledTimes(1);
  });

  it('销毁后关闭上下文，重复销毁与播放均安全', () => {
    const system = new SoundSystem(true, 0.5);
    const ctx = MockAudioContext.instances[0];

    system.destroy();

    expect(ctx.close).toHaveBeenCalledTimes(1);
    expect(() => system.destroy()).not.toThrow();
    expect(() => system.playHit()).not.toThrow();
  });
});
