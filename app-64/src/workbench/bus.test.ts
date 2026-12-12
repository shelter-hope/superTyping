// @vitest-environment jsdom
/**
 * 工作台事件总线测试：订阅/广播隔离、退订幂等、订阅者异常不中断广播、React hook 卸载自动退订。
 * 事件类型登记表当前为空，测试以结构化断言驱动门面行为。
 */
import { act, cleanup, renderHook } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { useWbEvent, wbBus } from './bus';

type Handler = (event: unknown) => void;
const bus = wbBus as unknown as {
  on: (appId: string, type: string, handler: Handler) => () => void;
  emit: (appId: string, type: string, event: unknown) => void;
};
const useEvent = useWbEvent as unknown as (appId: string, type: string, handler: Handler) => void;

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe('workbench wbBus', () => {
  it('按 appId + 事件名精确投递', () => {
    const received: unknown[] = [];
    bus.on('typing', 'achievement', (event) => received.push(event));

    bus.emit('typing', 'achievement', { id: 1 });
    bus.emit('social', 'achievement', { id: 2 });
    bus.emit('typing', 'other', { id: 3 });

    expect(received).toEqual([{ id: 1 }]);
  });

  it('同一事件多订阅者都会收到，退订后不再收到且可重复退订', () => {
    const first = vi.fn();
    const second = vi.fn();
    const offFirst = bus.on('app', 'notify', first);
    const offSecond = bus.on('app', 'notify', second);

    bus.emit('app', 'notify', 'a');
    expect(first).toHaveBeenCalledWith('a');
    expect(second).toHaveBeenCalledWith('a');

    offFirst();
    offFirst();
    bus.emit('app', 'notify', 'b');
    expect(first).toHaveBeenCalledTimes(1);
    expect(second).toHaveBeenLastCalledWith('b');

    offSecond();
    bus.emit('app', 'notify', 'c');
    expect(second).toHaveBeenCalledTimes(2);
  });

  it('订阅者异常被记录且不中断其余订阅者', () => {
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    const healthy = vi.fn();
    bus.on('app', 'boom', () => {
      throw new Error('handler failed');
    });
    bus.on('app', 'boom', healthy);

    bus.emit('app', 'boom', {});

    expect(healthy).toHaveBeenCalledTimes(1);
    expect(errorSpy).toHaveBeenCalledWith(
      expect.stringContaining('app::boom'),
      expect.any(Error)
    );
  });

  it('无订阅者时广播不报错', () => {
    expect(() => bus.emit('nobody', 'silent', null)).not.toThrow();
  });

  it('useWbEvent 在卸载时自动退订', () => {
    const handler = vi.fn();
    const { unmount } = renderHook(() => useEvent('typing', 'achievement', handler));

    act(() => bus.emit('typing', 'achievement', { id: 9 }));
    expect(handler).toHaveBeenCalledWith({ id: 9 });

    unmount();
    bus.emit('typing', 'achievement', { id: 10 });
    expect(handler).toHaveBeenCalledTimes(1);
  });
});
