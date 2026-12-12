// @vitest-environment jsdom
/**
 * useIsMobile 单测：按 768px 断点判断并在 media 变化事件时刷新。
 */
import { act, cleanup, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { useIsMobile } from './use-mobile';

let changeHandler: (() => void) | undefined;

beforeEach(() => {
  Object.defineProperty(window, 'matchMedia', {
    configurable: true,
    writable: true,
    value: vi.fn(() => ({
      matches: false,
      addEventListener: (_: string, handler: () => void) => {
        changeHandler = handler;
      },
      removeEventListener: vi.fn(),
    })),
  });
});

afterEach(() => {
  cleanup();
  changeHandler = undefined;
});

describe('hooks useIsMobile', () => {
  it('宽屏返回 false，窄屏返回 true', () => {
    window.innerWidth = 1280;
    const { result } = renderHook(() => useIsMobile());
    expect(result.current).toBe(false);

    act(() => {
      window.innerWidth = 375;
      changeHandler?.();
    });
    expect(result.current).toBe(true);
  });

  it('使用 767px 作为媒体查询上限', () => {
    renderHook(() => useIsMobile());
    expect(window.matchMedia).toHaveBeenCalledWith('(max-width: 767px)');
  });
});
