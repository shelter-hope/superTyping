// @vitest-environment jsdom
/**
 * useRoundComparison 单测：recordId 缺失不请求、成功回填、失败静默降级为 null。
 */
import { cleanup, renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const { getRoundComparison } = vi.hoisted(() => ({ getRoundComparison: vi.fn() }));

vi.mock('@/services/stats', () => ({ getRoundComparison }));

import { useRoundComparison } from './useRoundComparison';

beforeEach(() => {
  getRoundComparison.mockReset();
});

afterEach(cleanup);

describe('features/game/hooks useRoundComparison', () => {
  it('无 recordId 时不请求且保持空结果', () => {
    const { result } = renderHook(() => useRoundComparison(null));
    expect(getRoundComparison).not.toHaveBeenCalled();
    expect(result.current).toEqual({ comparison: null, loading: false });
  });

  it('有 recordId 时加载并回填对比数据', async () => {
    const comparison = { currentScore: 10, previousScore: 8 };
    getRoundComparison.mockResolvedValueOnce(comparison);

    const { result } = renderHook(() => useRoundComparison(66));
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(getRoundComparison).toHaveBeenCalledWith(66);
    expect(result.current.comparison).toEqual(comparison);
  });

  it('加载失败静默降级为 null', async () => {
    const warnSpy = vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    getRoundComparison.mockRejectedValueOnce(new Error('network'));

    const { result } = renderHook(() => useRoundComparison(7));
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.comparison).toBeNull();
    expect(warnSpy).toHaveBeenCalled();
    warnSpy.mockRestore();
  });

  it('recordId 变化时按新 ID 重新请求', async () => {
    getRoundComparison.mockResolvedValue({ currentScore: 1 });
    const { rerender } = renderHook(({ id }) => useRoundComparison(id), { initialProps: { id: 1 } });
    await waitFor(() => expect(getRoundComparison).toHaveBeenLastCalledWith(1));

    rerender({ id: 2 });
    await waitFor(() => expect(getRoundComparison).toHaveBeenLastCalledWith(2));
  });
});
