// @vitest-environment jsdom
/**
 * useAdminQuery 单测：校验自动/提交式两种取数模式、筛选回第一页、
 * 过期响应丢弃与错误回调，保证管理端列表行为在重构后不回退。
 */
import { act, cleanup, renderHook, waitFor } from '@testing-library/react';
import { createElement, StrictMode, type ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useAdminQuery, type AdminQueryParams } from './useAdminQuery';
import type { AdminPageResult } from '@/types/pagination';

interface Filters {
  keyword: string;
}

function pageOf<T>(items: T[], total = items.length): AdminPageResult<T> {
  return { items, total };
}

afterEach(cleanup);

describe('features/admin useAdminQuery', () => {
  it('自动模式挂载后取第一页并回填数据', async () => {
    const fetcher = vi.fn(async ({ page, pageSize, filters }: AdminQueryParams<Filters>) =>
      pageOf([{ id: `${page}-${pageSize}-${filters.keyword}` }], 42)
    );
    const { result } = renderHook(() =>
      useAdminQuery<{ id: string }, Filters>({ fetcher, initialFilters: { keyword: '' }, pageSize: 10 })
    );

    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(fetcher).toHaveBeenCalledTimes(1);
    expect(fetcher).toHaveBeenCalledWith({ page: 1, pageSize: 10, filters: { keyword: '' } });
    expect(result.current.items).toEqual([{ id: '1-10-' }]);
    expect(result.current.total).toBe(42);
    expect(result.current.totalPages).toBe(5);
  });

  it('修改筛选回到第一页，setPage 不小于 1', async () => {
    const fetcher = vi.fn(async ({ page, filters }: AdminQueryParams<Filters>) =>
      pageOf([{ page, keyword: filters.keyword }])
    );
    const { result } = renderHook(() =>
      useAdminQuery<{ page: number; keyword: string }, Filters>({ fetcher, initialFilters: { keyword: '' } })
    );
    await waitFor(() => expect(result.current.loading).toBe(false));

    act(() => result.current.setPage(3));
    await waitFor(() => expect(result.current.page).toBe(3));
    await waitFor(() => expect(fetcher).toHaveBeenLastCalledWith(expect.objectContaining({ page: 3 })));

    act(() => result.current.setPage(0));
    expect(result.current.page).toBe(1);

    act(() => result.current.setFilters({ keyword: 'abc' }));
    await waitFor(() => expect(result.current.filters).toEqual({ keyword: 'abc' }));
    expect(result.current.page).toBe(1);
    await waitFor(() =>
      expect(fetcher).toHaveBeenLastCalledWith(expect.objectContaining({ page: 1, filters: { keyword: 'abc' } }))
    );
  });

  it('函数式筛选更新可用', async () => {
    const fetcher = vi.fn(async () => pageOf([{ id: 1 }]));
    const { result } = renderHook(() =>
      useAdminQuery<{ id: number }, Filters>({ fetcher, initialFilters: { keyword: 'a' } })
    );
    await waitFor(() => expect(result.current.loading).toBe(false));

    act(() => result.current.setFilters((prev) => ({ ...prev, keyword: `${prev.keyword}b` })));
    await waitFor(() => expect(result.current.filters).toEqual({ keyword: 'ab' }));
  });

  it('丢弃过期响应，避免旧结果覆盖新筛选', async () => {
    let resolveFirst: ((value: AdminPageResult<string>) => void) | undefined;
    const fetcher = vi
      .fn<() => Promise<AdminPageResult<string>>>()
      .mockImplementationOnce(() => new Promise((resolve) => {
        resolveFirst = resolve;
      }))
      .mockResolvedValueOnce(pageOf(['new'], 1));

    const { result } = renderHook(() =>
      useAdminQuery<string, Filters>({ fetcher, initialFilters: { keyword: '' } })
    );
    act(() => result.current.setFilters({ keyword: 'next' }));

    await waitFor(() => expect(result.current.items).toEqual(['new']));
    resolveFirst?.(pageOf(['old'], 1));
    await act(async () => {
      await Promise.resolve();
    });
    expect(result.current.items).toEqual(['new']);
  });

  it('请求失败调用 onError 并结束 loading', async () => {
    const onError = vi.fn();
    const fetcher = vi.fn(async () => {
      throw new Error('boom');
    });
    const { result } = renderHook(() =>
      useAdminQuery<never, Filters>({ fetcher, initialFilters: { keyword: '' }, onError })
    );

    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(onError).toHaveBeenCalledTimes(1);
    expect(result.current.items).toEqual([]);
  });

  it('提交式模式只自动取一次，refresh 可同时覆盖页码与筛选', async () => {
    const fetcher = vi.fn(async ({ page, filters }: AdminQueryParams<Filters>) =>
      pageOf([{ page, keyword: filters.keyword }], 100)
    );
    const { result } = renderHook(() =>
      useAdminQuery<{ page: number; keyword: string }, Filters>({
        fetcher,
        initialFilters: { keyword: '' },
        pageSize: 20,
        auto: false,
      })
    );
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(fetcher).toHaveBeenCalledTimes(1);

    act(() => result.current.refresh(2, { keyword: 'x' }));
    await waitFor(() => expect(result.current.page).toBe(2));
    expect(fetcher).toHaveBeenLastCalledWith({ page: 2, pageSize: 20, filters: { keyword: 'x' } });
    expect(result.current.loading).toBe(false);
  });

  it('StrictMode 双挂载不会重复请求', async () => {
    const fetcher = vi.fn(async () => pageOf([{ id: 1 }]));
    const wrapper = ({ children }: { children: ReactNode }) => createElement(StrictMode, null, children);
    const { result } = renderHook(() => useAdminQuery<{ id: number }, Filters>({ fetcher, initialFilters: { keyword: '' } }), {
      wrapper,
    });
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(fetcher).toHaveBeenCalledTimes(1);
  });
});
