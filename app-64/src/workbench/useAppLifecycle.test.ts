// @vitest-environment jsdom
/**
 * 应用生命周期测试：激活/清理/停用顺序、钩子异常隔离、hook 依赖（用户态与 appId）重激活语义。
 * AuthContext 以替身注入，生命周期钩子用 spy 观察调用顺序与上下文快照。
 */
import { cleanup, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const auth = vi.hoisted(() => ({
  user: { userId: 1 } as { userId: number } | null,
  isAdmin: false,
}));

vi.mock('@/contexts/AuthContext', () => ({ useAuth: () => auth }));

import { activateApp, useAppLifecycle } from './useAppLifecycle';
import type { WorkbenchAppManifest } from './types';

function makeManifest(patch: Partial<WorkbenchAppManifest> = {}): WorkbenchAppManifest {
  return {
    id: 'typing',
    title: '打字',
    blurb: '',
    icon: 'keyboard',
    order: 1,
    enabled: true,
    basePath: '/typing',
    homePath: '/typing',
    routes: [],
    ...patch,
  };
}

beforeEach(() => {
  auth.user = { userId: 1 };
  auth.isAdmin = false;
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe('workbench activateApp', () => {
  it('未声明生命周期时返回空清理函数', () => {
    const cleanupFn = activateApp(makeManifest(), { user: auth.user, isAdmin: false, appId: 'typing' });

    expect(() => cleanupFn()).not.toThrow();
  });

  it('离开时先执行 onActivate 清理再调用 onDeactivate', () => {
    const calls: string[] = [];
    const ctx = { user: auth.user, isAdmin: false, appId: 'typing' };
    const cleanupFn = activateApp(
      makeManifest({
        lifecycle: {
          onActivate: (input) => {
            calls.push(`activate:${input.appId}`);
            return () => calls.push('cleanup');
          },
          onDeactivate: (input) => calls.push(`deactivate:${input.appId}`),
        },
      }),
      ctx
    );

    expect(calls).toEqual(['activate:typing']);
    cleanupFn();
    expect(calls).toEqual(['activate:typing', 'cleanup', 'deactivate:typing']);
  });

  it('onActivate 抛错时记录并继续执行停用钩子', () => {
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    const onDeactivate = vi.fn();
    const cleanupFn = activateApp(
      makeManifest({
        lifecycle: {
          onActivate: () => {
            throw new Error('activate boom');
          },
          onDeactivate,
        },
      }),
      { user: auth.user, isAdmin: false, appId: 'typing' }
    );

    cleanupFn();

    expect(errorSpy).toHaveBeenCalledWith(expect.stringContaining('onActivate 执行失败'), expect.any(Error));
    expect(onDeactivate).toHaveBeenCalledTimes(1);
  });

  it('清理函数与 onDeactivate 抛错都只记录不扩散', () => {
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    const cleanupFn = activateApp(
      makeManifest({
        lifecycle: {
          onActivate: () => () => {
            throw new Error('cleanup boom');
          },
          onDeactivate: () => {
            throw new Error('deactivate boom');
          },
        },
      }),
      { user: auth.user, isAdmin: false, appId: 'typing' }
    );

    expect(() => cleanupFn()).not.toThrow();
    expect(errorSpy).toHaveBeenCalledWith(expect.stringContaining('清理函数执行失败'), expect.any(Error));
    expect(errorSpy).toHaveBeenCalledWith(expect.stringContaining('onDeactivate 执行失败'), expect.any(Error));
  });
});

describe('workbench useAppLifecycle', () => {
  it('按当前用户态激活，卸载时清理并停用', () => {
    const calls: string[] = [];
    const manifest = makeManifest({
      lifecycle: {
        onActivate: (ctx) => {
          calls.push(`activate:${ctx.user?.userId ?? ''}`);
          return () => calls.push('cleanup');
        },
        onDeactivate: () => calls.push('deactivate'),
      },
    });

    const { unmount } = renderHook(() => useAppLifecycle(manifest));
    expect(calls).toEqual(['activate:1']);

    unmount();
    expect(calls).toEqual(['activate:1', 'cleanup', 'deactivate']);
  });

  it('无应用时零行为', () => {
    const onActivate = vi.fn();
    renderHook(() => useAppLifecycle(undefined));

    expect(onActivate).not.toHaveBeenCalled();
  });

  it('同 appId 的应用内跳转不重复激活，切换 appId 或登录态才重新激活', () => {
    const onActivate = vi.fn();
    const lifecycle = { onActivate };
    const { rerender } = renderHook(({ manifest }) => useAppLifecycle(manifest), {
      initialProps: { manifest: makeManifest({ lifecycle }) },
    });
    expect(onActivate).toHaveBeenCalledTimes(1);

    rerender({ manifest: makeManifest({ lifecycle, title: '改名' }) });
    expect(onActivate).toHaveBeenCalledTimes(1);

    rerender({ manifest: makeManifest({ id: 'lab', lifecycle }) });
    expect(onActivate).toHaveBeenCalledTimes(2);

    auth.user = null;
    rerender({ manifest: makeManifest({ id: 'lab', lifecycle }) });
    expect(onActivate).toHaveBeenCalledTimes(3);
  });
});
