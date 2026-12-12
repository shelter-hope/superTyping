// @vitest-environment jsdom
/**
 * useCharTypePreference 单测：进入时按当前模式加载字符类型、保存成功/失败与空选择拦截。
 */
import { act, cleanup, renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const { getGameCharTypes, updateGameCharTypes } = vi.hoisted(() => ({
  getGameCharTypes: vi.fn(),
  updateGameCharTypes: vi.fn(),
}));

vi.mock('@/services/game', () => ({ getGameCharTypes, updateGameCharTypes }));

import { useCharTypePreference } from './useCharTypePreference';
import type { GameConfig } from '@/types/game';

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

beforeEach(() => {
  getGameCharTypes.mockReset();
  updateGameCharTypes.mockReset();
});

afterEach(cleanup);

describe('features/game/prepare useCharTypePreference', () => {
  it('按当前模式加载字符类型并回填配置', async () => {
    getGameCharTypes.mockResolvedValueOnce({ charTypes: ['lower', 'number'] });
    const updateConfig = vi.fn();
    const toast = vi.fn();

    renderHook(() => useCharTypePreference(1, configOf(), updateConfig, toast));

    await waitFor(() => expect(updateConfig).toHaveBeenCalledTimes(1));
    expect(getGameCharTypes).toHaveBeenCalledWith('endless');
    expect(updateConfig).toHaveBeenCalledWith({
      enableLowercase: true,
      enableUppercase: false,
      enableNumbers: true,
      enablePunctuation: false,
      enableOperators: false,
      enableSpecialChars: false,
      enableChinese: false,
      selectedChars: 'lower,number',
    });
  });

  it('未登录不加载', () => {
    const updateConfig = vi.fn();
    renderHook(() => useCharTypePreference(undefined, configOf(), updateConfig, vi.fn()));
    expect(getGameCharTypes).not.toHaveBeenCalled();
  });

  it('加载失败只记录错误，不覆盖配置', async () => {
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    getGameCharTypes.mockRejectedValueOnce(new Error('network'));
    const updateConfig = vi.fn();

    renderHook(() => useCharTypePreference(2, configOf(), updateConfig, vi.fn()));

    await waitFor(() => expect(errorSpy).toHaveBeenCalled());
    expect(updateConfig).not.toHaveBeenCalled();
    errorSpy.mockRestore();
  });

  it('至少保留一种字符类型，空选择直接拦截', async () => {
    const updateConfig = vi.fn();
    const toast = vi.fn();
    const { result } = renderHook(() =>
      useCharTypePreference(1, configOf({ enableLowercase: false }), updateConfig, toast)
    );
    const empty = configOf({ enableLowercase: false });

    let ok = true;
    await act(async () => {
      ok = await result.current.persistCharTypes(empty);
    });
    expect(ok).toBe(false);
    expect(updateGameCharTypes).not.toHaveBeenCalled();
    expect(toast).toHaveBeenCalledWith(expect.objectContaining({ variant: 'destructive' }));
  });

  it('保存成功返回 true，失败提示并返回 false', async () => {
    const toast = vi.fn();
    const { result } = renderHook(() => useCharTypePreference(1, configOf(), vi.fn(), toast));
    updateGameCharTypes.mockResolvedValueOnce(true);

    let ok = false;
    await act(async () => {
      ok = await result.current.persistCharTypes(configOf({ enableNumbers: true }));
    });
    expect(ok).toBe(true);
    expect(updateGameCharTypes).toHaveBeenCalledWith('endless', ['lower', 'number']);

    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    updateGameCharTypes.mockRejectedValueOnce(new Error('保存超时'));
    await act(async () => {
      ok = await result.current.persistCharTypes(configOf());
    });
    expect(ok).toBe(false);
    expect(toast).toHaveBeenLastCalledWith(
      expect.objectContaining({ title: '保存失败', description: '保存超时', variant: 'destructive' })
    );
    errorSpy.mockRestore();
  });
});
