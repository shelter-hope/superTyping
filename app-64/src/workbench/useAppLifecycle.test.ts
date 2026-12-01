import { afterEach, describe, expect, it, vi } from 'vitest';
import { activateApp } from './useAppLifecycle';
import type { AppLifecycle, AppRuntimeCtx, WorkbenchAppManifest } from './types';

/**
 * 生命周期执行器测试：激活/停用调用顺序协议（activate 清理先于 onDeactivate）、
 * 默认无 lifecycle 零行为、钩子异常不外溢。hook 侧仅是 effect 薄封装，行为由本执行器保证。
 */

const spyConsole = vi.spyOn(console, 'error').mockImplementation(() => {});

afterEach(() => {
  spyConsole.mockClear();
});

const CTX: AppRuntimeCtx = { user: { userId: 1 }, isAdmin: false, appId: 'typing' };

function makeManifest(lifecycle?: AppLifecycle): WorkbenchAppManifest {
  return {
    id: 'typing',
    title: '打字',
    blurb: '',
    icon: '',
    order: 1,
    enabled: true,
    basePath: '/apps/typing',
    homePath: '/apps/typing',
    routes: [],
    lifecycle,
  };
}

describe('activateApp 生命周期执行器', () => {
  it('进入时调用 onActivate 且传入运行时上下文', () => {
    const onActivate = vi.fn();
    const deactivate = activateApp(makeManifest({ onActivate }), CTX);
    deactivate();

    expect(onActivate).toHaveBeenCalledWith(CTX);
  });

  it('离开时先执行 onActivate 返回的清理函数，再调 onDeactivate（协议顺序）', () => {
    const order: string[] = [];
    const deactivate = activateApp(
      makeManifest({
        onActivate: () => {
          order.push('activate');
          return () => order.push('activate-cleanup');
        },
        onDeactivate: () => order.push('deactivate'),
      }),
      CTX
    );

    deactivate();
    expect(order).toEqual(['activate', 'activate-cleanup', 'deactivate']);
  });

  it('未声明 lifecycle 时零行为：返回的清理函数为安全 no-op', () => {
    expect(() => activateApp(makeManifest(undefined), CTX)()).not.toThrow();
    expect(() => activateApp(makeManifest({}), CTX)()).not.toThrow();
    expect(spyConsole).not.toHaveBeenCalled();
  });

  it('onActivate 返回非函数（void）时清理阶段安全', () => {
    const onDeactivate = vi.fn();
    const deactivate = activateApp(
      makeManifest({ onActivate: () => undefined, onDeactivate }),
      CTX
    );

    expect(() => deactivate()).not.toThrow();
    expect(onDeactivate).toHaveBeenCalledTimes(1);
  });

  it('onActivate 抛异常不外溢：有日志且清理阶段仍调 onDeactivate', () => {
    const onDeactivate = vi.fn();
    const deactivate = activateApp(
      makeManifest({
        onActivate: () => {
          throw new Error('boom');
        },
        onDeactivate,
      }),
      CTX
    );

    expect(() => deactivate()).not.toThrow();
    expect(spyConsole).toHaveBeenCalledWith(expect.stringContaining('onActivate'), expect.any(Error));
    expect(onDeactivate).toHaveBeenCalledTimes(1);
  });

  it('清理函数或 onDeactivate 抛异常均有日志且互不阻断', () => {
    const order: string[] = [];
    const deactivate = activateApp(
      makeManifest({
        onActivate: () => () => {
          throw new Error('cleanup-boom');
        },
        onDeactivate: () => {
          order.push('deactivate');
          throw new Error('deactivate-boom');
        },
      }),
      CTX
    );

    expect(() => deactivate()).not.toThrow();
    // 清理函数异常不得阻断 onDeactivate（顺序协议优先于异常）
    expect(order).toEqual(['deactivate']);
    expect(spyConsole).toHaveBeenCalledTimes(2);
  });
});
