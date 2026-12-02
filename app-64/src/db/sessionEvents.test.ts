import { afterEach, describe, expect, it, vi } from 'vitest';
import { emitSessionExpired, subscribeSessionExpired } from './sessionEvents';

/** 会话失效广播：AuthContext 依赖该事件完成清空用户与跳转（F-03）。 */
describe('sessionEvents 会话失效事件', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('订阅者会收到广播，取消订阅后不再收到', () => {
    const handler = vi.fn();
    const unsubscribe = subscribeSessionExpired(handler);

    emitSessionExpired();
    expect(handler).toHaveBeenCalledTimes(1);

    unsubscribe();
    emitSessionExpired();
    expect(handler).toHaveBeenCalledTimes(1);
  });

  it('单个订阅者抛错不影响其他订阅者', () => {
    const consoleSpy = vi.spyOn(console, 'error').mockImplementation(() => {});
    const broken = vi.fn(() => {
      throw new Error('boom');
    });
    const healthy = vi.fn();
    const unsubscribeBroken = subscribeSessionExpired(broken);
    const unsubscribeHealthy = subscribeSessionExpired(healthy);

    emitSessionExpired();

    expect(broken).toHaveBeenCalledTimes(1);
    expect(healthy).toHaveBeenCalledTimes(1);
    expect(consoleSpy).toHaveBeenCalled();

    unsubscribeBroken();
    unsubscribeHealthy();
  });
});
