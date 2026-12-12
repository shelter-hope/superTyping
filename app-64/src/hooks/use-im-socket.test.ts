// @vitest-environment jsdom
/**
 * useImSocket 单测：enabled 控制连接引用计数，事件回调始终走最新闭包。
 */
import { act, cleanup, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const socket = vi.hoisted(() => {
  const statusListeners = new Set<(status: string) => void>();
  const eventListeners = new Set<(event: { type: string }) => void>();
  return {
    statusListeners,
    eventListeners,
    getStatus: vi.fn(() => 'idle'),
    onStatus: vi.fn((listener: (status: string) => void) => {
      statusListeners.add(listener);
      return () => statusListeners.delete(listener);
    }),
    onEvent: vi.fn((listener: (event: { type: string }) => void) => {
      eventListeners.add(listener);
      return () => eventListeners.delete(listener);
    }),
    acquire: vi.fn(),
    release: vi.fn(),
  };
});

vi.mock('@/services/imSocket', () => ({ imSocket: socket }));

import { useImSocket } from './use-im-socket';

beforeEach(() => {
  socket.statusListeners.clear();
  socket.eventListeners.clear();
  socket.getStatus.mockReset().mockReturnValue('idle');
  socket.onStatus.mockClear();
  socket.onEvent.mockClear();
  socket.acquire.mockClear();
  socket.release.mockClear();
});

afterEach(cleanup);

describe('hooks useImSocket', () => {
  it('启用时建立连接并把状态变化同步到组件', () => {
    const onEvent = vi.fn();
    const { result } = renderHook(() => useImSocket(onEvent));

    expect(socket.acquire).toHaveBeenCalledTimes(1);
    expect(result.current).toBe('idle');

    act(() => {
      socket.statusListeners.forEach((listener) => listener('open'));
    });
    expect(result.current).toBe('open');
  });

  it('推送事件转发给最新回调，而不是首次渲染的闭包', () => {
    const first = vi.fn();
    const second = vi.fn();
    const { rerender } = renderHook(({ handler }) => useImSocket(handler), { initialProps: { handler: first } });
    rerender({ handler: second });

    act(() => {
      socket.eventListeners.forEach((listener) => listener({ type: 'MESSAGE' }));
    });
    expect(first).not.toHaveBeenCalled();
    expect(second).toHaveBeenCalledWith({ type: 'MESSAGE' });
  });

  it('卸载时释放连接并注销监听', () => {
    const { unmount } = renderHook(() => useImSocket(vi.fn()));
    unmount();
    expect(socket.release).toHaveBeenCalledTimes(1);
    expect(socket.statusListeners.size).toBe(0);
    expect(socket.eventListeners.size).toBe(0);
  });

  it('enabled=false 时不建立连接', () => {
    renderHook(() => useImSocket(vi.fn(), false));
    expect(socket.acquire).not.toHaveBeenCalled();
    expect(socket.onEvent).not.toHaveBeenCalled();
  });
});
