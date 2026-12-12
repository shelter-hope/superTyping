/**
 * 管理后台列表查询统一入口：页码、页大小、筛选与过期响应守卫。
 * 职责边界：只负责数据获取与状态；错误提示由 onError 交给调用方，保留各页既有文案。
 */
import { useCallback, useEffect, useRef, useState } from 'react';
import type { AdminPageResult } from '@/types/pagination';

export type { AdminPageResult } from '@/types/pagination';

export interface AdminQueryParams<F> {
  page: number;
  pageSize: number;
  filters: F;
}

interface UseAdminQueryOptions<T, F> {
  fetcher: (params: AdminQueryParams<F>) => Promise<AdminPageResult<T>>;
  initialFilters: F;
  pageSize?: number;
  /** false 时需手动调用 refresh（提交式查询）；默认自动跟随 page/filters 变化 */
  auto?: boolean;
  onError?: (error: unknown) => void;
}

export function useAdminQuery<T, F>({
  fetcher,
  initialFilters,
  pageSize = 20,
  auto = true,
  onError,
}: UseAdminQueryOptions<T, F>) {
  const [items, setItems] = useState<T[]>([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(1);
  const [filters, setFiltersState] = useState<F>(initialFilters);
  const [loading, setLoading] = useState(auto);

  // 用 ref 持有最新值，避免把这些高频变化的对象放进 fetch 回调依赖导致重复请求
  const fetcherRef = useRef(fetcher);
  fetcherRef.current = fetcher;
  const onErrorRef = useRef(onError);
  onErrorRef.current = onError;
  const filtersRef = useRef(filters);
  filtersRef.current = filters;
  const pageRef = useRef(page);
  pageRef.current = page;
  const requestIdRef = useRef(0);
  const lastKeyRef = useRef('');
  const initialLoadedRef = useRef(false);

  const load = useCallback(
    async (targetPage: number, targetFilters: F) => {
      const requestId = ++requestIdRef.current;
      setLoading(true);
      try {
        const result = await fetcherRef.current({ page: targetPage, pageSize, filters: targetFilters });
        // 丢弃过期响应，避免快速切换筛选时旧结果覆盖新结果
        if (requestIdRef.current !== requestId) return;
        setItems(result.items);
        setTotal(result.total);
      } catch (error) {
        if (requestIdRef.current !== requestId) return;
        onErrorRef.current?.(error);
      } finally {
        if (requestIdRef.current === requestId) setLoading(false);
      }
    },
    [pageSize]
  );

  useEffect(() => {
    if (!auto) {
      // 提交式查询（如公告筛选）只在挂载时取一次，后续由调用方显式 refresh
      if (initialLoadedRef.current) return;
      initialLoadedRef.current = true;
      void load(page, filters);
      return;
    }
    const key = `${page}|${JSON.stringify(filters)}`;
    // StrictMode 双挂载会以相同参数触发两次，第二次直接跳过
    if (lastKeyRef.current === key) return;
    lastKeyRef.current = key;
    void load(page, filters);
  }, [auto, load, page, filters]);

  const setFilters = useCallback((next: F | ((prev: F) => F)) => {
    setFiltersState((prev) => (typeof next === 'function' ? (next as (p: F) => F)(prev) : next));
    // 筛选变化必须回到第一页，否则可能出现空页
    setPage(1);
  }, []);

  const setPageSafe = useCallback((next: number) => {
    setPage(Math.max(1, next));
  }, []);

  /**
   * 手动刷新：提交式查询可同时覆盖页码与筛选（state 更新触发的 effect 会因 key 命中而跳过），
   * 避免「先 setPage 再 refresh」读到旧 page 的竞态。
   */
  const refresh = useCallback(
    (targetPage?: number, targetFilters?: F) => {
      const nextPage = Math.max(1, targetPage ?? pageRef.current);
      const nextFilters = targetFilters ?? filtersRef.current;
      lastKeyRef.current = `${nextPage}|${JSON.stringify(nextFilters)}`;
      if (nextPage !== pageRef.current) setPage(nextPage);
      if (targetFilters !== undefined) setFiltersState(targetFilters);
      void load(nextPage, nextFilters);
    },
    [load]
  );

  const totalPages = Math.max(1, Math.ceil(total / pageSize));

  return {
    items,
    total,
    page,
    pageSize,
    totalPages,
    loading,
    filters,
    setFilters,
    setPage: setPageSafe,
    refresh,
  };
}
