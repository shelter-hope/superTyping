// @vitest-environment jsdom
/**
 * useFullscreen 单测：进入/退出全屏、标准与前缀 API 回退、容器缺失与浏览器不支持的错误分支。
 */
import { act, cleanup, renderHook } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { useFullscreen } from './useFullscreen';

type FullscreenDocument = Document & Record<string, unknown>;

afterEach(() => {
  cleanup();
  Object.defineProperty(document, 'fullscreenElement', { configurable: true, value: null });
  Reflect.deleteProperty(document, 'exitFullscreen');
  Reflect.deleteProperty(document, 'webkitExitFullscreen');
});

describe('features/game/hooks useFullscreen', () => {
  it('同步文档全屏状态并随事件更新', () => {
    const element = document.createElement('div');
    const { result } = renderHook(() => useFullscreen({ current: element }));
    expect(result.current.isFullscreen).toBe(false);

    Object.defineProperty(document, 'fullscreenElement', { configurable: true, value: element });
    act(() => {
      document.dispatchEvent(new Event('fullscreenchange'));
    });
    expect(result.current.isFullscreen).toBe(true);

    Object.defineProperty(document, 'fullscreenElement', { configurable: true, value: null });
    act(() => {
      document.dispatchEvent(new Event('fullscreenchange'));
    });
    expect(result.current.isFullscreen).toBe(false);
  });

  it('未全屏时调用元素 requestFullscreen', async () => {
    const element = document.createElement('div');
    const request = vi.fn(async () => undefined);
    (element as unknown as { requestFullscreen: typeof request }).requestFullscreen = request;
    const { result } = renderHook(() => useFullscreen({ current: element }));

    await act(async () => {
      await result.current.toggleFullscreen();
    });
    expect(request).toHaveBeenCalled();
  });

  it('标准 API 缺失时回退到 webkit 前缀', async () => {
    const element = document.createElement('div') as unknown as HTMLElement & {
      webkitRequestFullscreen: () => Promise<void>;
    };
    element.webkitRequestFullscreen = vi.fn(async () => undefined);
    const { result } = renderHook(() => useFullscreen({ current: element }));

    await act(async () => {
      await result.current.toggleFullscreen();
    });
    expect(element.webkitRequestFullscreen).toHaveBeenCalled();
  });

  it('全屏中调用 exitFullscreen 或前缀退出', async () => {
    const element = document.createElement('div');
    const doc = document as FullscreenDocument;
    Object.defineProperty(document, 'fullscreenElement', { configurable: true, value: element });
    const exit = vi.fn(async () => undefined);
    doc.exitFullscreen = exit;
    const { result } = renderHook(() => useFullscreen({ current: element }));

    await act(async () => {
      await result.current.toggleFullscreen();
    });
    expect(exit).toHaveBeenCalled();
  });

  it('容器缺失或浏览器不支持时抛出明确错误', async () => {
    const empty = renderHook(() => useFullscreen({ current: null }));
    await expect(empty.result.current.toggleFullscreen()).rejects.toThrow('游戏容器未加载');

    const bare = document.createElement('div');
    const unsupported = renderHook(() => useFullscreen({ current: bare }));
    await expect(unsupported.result.current.toggleFullscreen()).rejects.toThrow('浏览器不支持全屏API');
  });

  it('卸载时注销全屏事件监听', () => {
    const removeSpy = vi.spyOn(document, 'removeEventListener');
    const { unmount } = renderHook(() => useFullscreen({ current: document.createElement('div') }));
    unmount();
    expect(removeSpy).toHaveBeenCalledWith('fullscreenchange', expect.any(Function));
    removeSpy.mockRestore();
  });
});
