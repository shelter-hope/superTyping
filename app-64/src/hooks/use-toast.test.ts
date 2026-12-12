// @vitest-environment jsdom
/**
 * use-toast 测试：reducer 四条动作、去重键与时间窗、toast() 动作，以及 hook 订阅/关闭回调/延迟移除。
 * 去重窗口与 4 秒移除使用假计时器，避免真实等待。
 */
import { act, cleanup, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { reducer, shouldSuppressToast, toast, toastIdentity, useToast } from '@/hooks/use-toast';

describe('toast dedupe', () => {
  it('suppresses the same toast inside two seconds', () => {
    expect(shouldSuppressToast(undefined, 1000)).toBe(false);
    expect(shouldSuppressToast(1000, 2500)).toBe(true);
    expect(shouldSuppressToast(1000, 3000)).toBe(false);
  });

  it('identity 只拼接字符串标题与描述', () => {
    expect(toastIdentity('标题', '描述')).toBe('标题\n描述');
    expect(toastIdentity(undefined, '描述')).toBe('\n描述');
    expect(toastIdentity(1 as never, {} as never)).toBe('\n');
  });
});

describe('toast reducer', () => {
  it('ADD_TOAST 置顶且受单条上限约束', () => {
    const first = reducer({ toasts: [] }, { type: 'ADD_TOAST', toast: { id: '1' } as never });
    expect(first.toasts.map((item) => item.id)).toEqual(['1']);

    const second = reducer(first, { type: 'ADD_TOAST', toast: { id: '2' } as never });
    expect(second.toasts.map((item) => item.id)).toEqual(['2']);
  });

  it('UPDATE_TOAST 只更新匹配 id', () => {
    const state = { toasts: [{ id: '1', title: '旧' }, { id: '2', title: '保留' }] } as never;
    const next = reducer(state, {
      type: 'UPDATE_TOAST',
      toast: { id: '1', title: '新' },
    });

    expect(next.toasts[0]).toMatchObject({ id: '1', title: '新' });
    expect(next.toasts[1]).toMatchObject({ id: '2', title: '保留' });
  });

  it('DISMISS_TOAST 指定 id 只关闭目标', () => {
    const state = { toasts: [{ id: '1', open: true }, { id: '2', open: true }] } as never;
    const next = reducer(state, { type: 'DISMISS_TOAST', toastId: '1' });

    expect(next.toasts.map((item) => item.open)).toEqual([false, true]);
  });

  it('DISMISS_TOAST 不带 id 关闭全部', () => {
    const state = { toasts: [{ id: '1', open: true }, { id: '2', open: true }] } as never;
    const next = reducer(state, { type: 'DISMISS_TOAST' });

    expect(next.toasts.map((item) => item.open)).toEqual([false, false]);
  });

  it('REMOVE_TOAST 指定 id 过滤，缺省清空全部', () => {
    const state = { toasts: [{ id: '1' }, { id: '2' }] } as never;

    expect(reducer(state, { type: 'REMOVE_TOAST', toastId: '1' }).toasts).toEqual([{ id: '2' }]);
    expect(reducer(state, { type: 'REMOVE_TOAST' }).toasts).toEqual([]);
  });
});

describe('toast 动作', () => {
  it('相同标题与描述在去重窗口内返回同一 id', () => {
    const first = toast({ title: '去重验证' });
    const second = toast({ title: '去重验证' });

    expect(second.id).toBe(first.id);
    expect(second.update({} as never)).toBeUndefined();
    expect(() => second.dismiss()).not.toThrow();
  });

  it('不同内容生成不同 id，且更新与关闭不抛错', () => {
    const first = toast({ title: '唯一标题 A' });
    const second = toast({ title: '唯一标题 B' });

    expect(first.id).not.toBe(second.id);
    expect(() => first.update({ title: '已更新' } as never)).not.toThrow();
    expect(() => first.dismiss()).not.toThrow();
  });
});

describe('useToast hook', () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => {
    cleanup();
    vi.runOnlyPendingTimers();
    vi.useRealTimers();
  });

  it('订阅新弹窗，onOpenChange(false) 关闭，4 秒后移除', () => {
    const { result } = renderHook(() => useToast());

    act(() => {
      toast({ title: '订阅测试' });
    });
    expect(result.current.toasts).toHaveLength(1);
    expect(result.current.toasts[0].open).toBe(true);

    act(() => {
      result.current.toasts[0].onOpenChange?.(false);
    });
    expect(result.current.toasts[0].open).toBe(false);

    act(() => {
      vi.advanceTimersByTime(4000);
    });
    expect(result.current.toasts).toHaveLength(0);
  });

  it('dismiss() 不带 id 关闭全部弹窗', () => {
    const { result } = renderHook(() => useToast());
    act(() => {
      toast({ title: '批量关闭' });
    });

    act(() => result.current.dismiss());
    expect(result.current.toasts.every((item) => item.open === false)).toBe(true);
  });

  it('去重窗口结束后允许再次弹出同内容', () => {
    const first = toast({ title: '窗口过期' });
    const second = toast({ title: '窗口过期' });
    expect(second.id).toBe(first.id);

    act(() => {
      vi.advanceTimersByTime(2100);
    });
    const third = toast({ title: '窗口过期' });
    expect(third.id).not.toBe(first.id);
  });
});
