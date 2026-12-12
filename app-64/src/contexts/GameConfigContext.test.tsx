// @vitest-environment jsdom
/**
 * GameConfigContext 测试：本地配置读取与兼容迁移、非法数据回退、更新/重置持久化、Provider 外使用报错。
 * 直接操作 localStorage，验证的是跨页面共享的游戏配置契约。
 */
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { GameConfigProvider, useGameConfig } from './GameConfigContext';

function Probe() {
  const { config, updateConfig, resetConfig } = useGameConfig();
  return (
    <div>
      <span data-testid="mode">{config.gameMode}</span>
      <span data-testid="sound">{String(config.soundEnabled)}</span>
      <span data-testid="chinese">{String(config.enableChinese)}</span>
      <button type="button" onClick={() => updateConfig({ enableChinese: true, soundEnabled: false })}>
        更新
      </button>
      <button type="button" onClick={resetConfig}>
        重置
      </button>
    </div>
  );
}

function renderProbe() {
  render(
    <GameConfigProvider>
      <Probe />
    </GameConfigProvider>
  );
}

beforeEach(() => localStorage.clear());
afterEach(cleanup);

describe('contexts GameConfigContext', () => {
  it('无本地缓存时使用默认配置', () => {
    renderProbe();

    expect(screen.getByTestId('mode').textContent).toBe('endless');
    expect(screen.getByTestId('sound').textContent).toBe('true');
    expect(screen.getByTestId('chinese').textContent).toBe('false');
  });

  it('读取本地配置并与默认值合并', () => {
    localStorage.setItem('gameConfig', JSON.stringify({ enableChinese: true, soundEnabled: false }));
    renderProbe();

    expect(screen.getByTestId('chinese').textContent).toBe('true');
    expect(screen.getByTestId('sound').textContent).toBe('false');
    expect(screen.getByTestId('mode').textContent).toBe('endless');
  });

  it('旧模式 timed/survival 迁移为 limit，未知模式回落 endless', () => {
    localStorage.setItem('gameConfig', JSON.stringify({ gameMode: 'timed' }));
    renderProbe();
    expect(screen.getByTestId('mode').textContent).toBe('limit');
    cleanup();

    localStorage.setItem('gameConfig', JSON.stringify({ gameMode: 'survival' }));
    renderProbe();
    expect(screen.getByTestId('mode').textContent).toBe('limit');
    cleanup();

    localStorage.setItem('gameConfig', JSON.stringify({ gameMode: 'unknown' }));
    renderProbe();
    expect(screen.getByTestId('mode').textContent).toBe('endless');
  });

  it('本地缓存损坏时回退默认配置', () => {
    localStorage.setItem('gameConfig', '{broken');
    renderProbe();

    expect(screen.getByTestId('mode').textContent).toBe('endless');
  });

  it('更新配置写回 localStorage，重置清除为默认值', () => {
    renderProbe();

    fireEvent.click(screen.getByRole('button', { name: '更新' }));

    expect(screen.getByTestId('chinese').textContent).toBe('true');
    expect(screen.getByTestId('sound').textContent).toBe('false');
    expect(JSON.parse(localStorage.getItem('gameConfig')!)).toMatchObject({
      enableChinese: true,
      soundEnabled: false,
    });

    fireEvent.click(screen.getByRole('button', { name: '重置' }));

    expect(screen.getByTestId('chinese').textContent).toBe('false');
    expect(screen.getByTestId('sound').textContent).toBe('true');
    expect(JSON.parse(localStorage.getItem('gameConfig')!)).toMatchObject({
      enableChinese: false,
      gameMode: 'endless',
    });
  });

  it('在 Provider 外调用时抛出明确错误', () => {
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);

    expect(() => render(<Probe />)).toThrow('useGameConfig必须在GameConfigProvider内部使用');

    errorSpy.mockRestore();
  });
});
