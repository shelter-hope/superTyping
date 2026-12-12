// @vitest-environment jsdom
/**
 * usePrepareDictionaries 单测：自定义与系统词库并联加载，系统词库失败降级为空列表。
 */
import { cleanup, renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const { getUserDictionaries, getSystemDictionaries } = vi.hoisted(() => ({
  getUserDictionaries: vi.fn(),
  getSystemDictionaries: vi.fn(),
}));

vi.mock('@/services/dictionary', () => ({ getUserDictionaries, getSystemDictionaries }));

import { usePrepareDictionaries } from './usePrepareDictionaries';

beforeEach(() => {
  getUserDictionaries.mockReset();
  getSystemDictionaries.mockReset();
});

afterEach(cleanup);

describe('features/game/prepare usePrepareDictionaries', () => {
  it('未登录不请求', () => {
    renderHook(() => usePrepareDictionaries(undefined));
    expect(getUserDictionaries).not.toHaveBeenCalled();
    expect(getSystemDictionaries).not.toHaveBeenCalled();
  });

  it('同时回填自定义与系统词库', async () => {
    getUserDictionaries.mockResolvedValueOnce([{ id: 1, name: '我的词库' }]);
    getSystemDictionaries.mockResolvedValueOnce([{ id: 9, name: '系统词库' }]);

    const { result } = renderHook(() => usePrepareDictionaries(1));
    await waitFor(() => expect(result.current.dictionaries).toEqual([{ id: 1, name: '我的词库' }]));
    expect(result.current.systemDictionaries).toEqual([{ id: 9, name: '系统词库' }]);
  });

  it('系统词库失败时降级为空列表，不影响自定义词库', async () => {
    getUserDictionaries.mockResolvedValueOnce([{ id: 1, name: '我的词库' }]);
    getSystemDictionaries.mockRejectedValueOnce(new Error('offline'));

    const { result } = renderHook(() => usePrepareDictionaries(1));
    await waitFor(() => expect(result.current.dictionaries).toHaveLength(1));
    expect(result.current.systemDictionaries).toEqual([]);
  });

  it('自定义词库失败只记录错误，保持空列表', async () => {
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    getUserDictionaries.mockRejectedValueOnce(new Error('boom'));
    getSystemDictionaries.mockResolvedValueOnce([]);

    const { result } = renderHook(() => usePrepareDictionaries(1));
    await waitFor(() => expect(errorSpy).toHaveBeenCalled());
    expect(result.current.dictionaries).toEqual([]);
    expect(result.current.systemDictionaries).toEqual([]);
    errorSpy.mockRestore();
  });
});
