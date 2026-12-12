import { beforeEach, describe, expect, it, vi } from 'vitest';

const { api } = vi.hoisted(() => ({
  api: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    patch: vi.fn(),
    delete: vi.fn(),
  },
}));

vi.mock('@/db/client', () => ({ apiClient: api }));

import {
  analyzeTypingBehavior,
  getAccuracyTrend,
  getErrorComparison,
  getMostErrorCharacters,
  getPeriodComparison,
  getProgressTrend,
  getRoundComparison,
  getRoundTrend,
  getSpeedTrend,
  getTopKeyConfusions,
  getTrainingPack,
  getTrainingSuggestions,
  getTrendData,
  getUserCharacterStats,
  getWeakCharacters,
  updateCharacterStat,
  updateCharacterStatsBatch,
} from './stats';

beforeEach(() => {
  Object.values(api).forEach((method) => method.mockReset());
  api.get.mockResolvedValue({ data: { data: undefined } });
  api.post.mockResolvedValue({ data: { data: undefined } });
});

describe('services/stats 写入', () => {
  it('单个字符更新复用批量接口', async () => {
    await updateCharacterStat('a', true);

    expect(api.post).toHaveBeenCalledWith('/stats/character/batch', {
      updates: [{ charValue: 'a', isCorrect: true }],
    });
  });

  it('批量字符更新原样提交', async () => {
    const updates = [
      { charValue: 'a', isCorrect: true },
      { charValue: 'b', isCorrect: false },
    ];

    await updateCharacterStatsBatch(updates);

    expect(api.post).toHaveBeenCalledWith('/stats/character/batch', { updates });
  });
});

describe('services/stats 查询', () => {
  it('字符统计缺省返回空数组', async () => {
    expect(await getUserCharacterStats()).toEqual([]);

    api.get.mockResolvedValueOnce({ data: { data: [{ charValue: 'a' }] } });
    expect(await getUserCharacterStats()).toEqual([{ charValue: 'a' }]);
    expect(api.get).toHaveBeenCalledWith('/stats/character');
  });

  it('弱项与高错字符默认取 10 条，可自定义', async () => {
    await getWeakCharacters();
    await getMostErrorCharacters(5);

    expect(api.get).toHaveBeenNthCalledWith(1, '/stats/character/weak', { params: { limit: 10 } });
    expect(api.get).toHaveBeenNthCalledWith(2, '/stats/character/weak', { params: { limit: 5 } });
  });

  it('行为分析与建议按用户路径拼接', async () => {
    api.get.mockResolvedValue({ data: { data: { ok: true } } });

    expect(await analyzeTypingBehavior(9)).toEqual({ ok: true });
    expect(await getTrainingSuggestions(9)).toEqual({ ok: true });
    expect(api.get).toHaveBeenNthCalledWith(1, '/stats/typing-behavior/9');
    expect(api.get).toHaveBeenNthCalledWith(2, '/stats/training-suggestions/9');
  });

  it('周期与趋势查询携带参数', async () => {
    await getProgressTrend(3, 'month');
    await getTrendData(3, 'week');
    await getSpeedTrend(3, '3days');
    await getAccuracyTrend(3, 'year');
    await getErrorComparison(3);

    expect(api.get).toHaveBeenNthCalledWith(1, '/stats/progress-trend', {
      params: { userId: 3, period: 'month' },
    });
    expect(api.get).toHaveBeenNthCalledWith(2, '/stats/trend', {
      params: { userId: 3, timeRange: 'week' },
    });
    expect(api.get).toHaveBeenNthCalledWith(3, '/stats/speed-trend', {
      params: { userId: 3, timeRange: '3days' },
    });
    expect(api.get).toHaveBeenNthCalledWith(4, '/stats/accuracy-trend', {
      params: { userId: 3, timeRange: 'year' },
    });
    expect(api.get).toHaveBeenNthCalledWith(5, '/stats/error-comparison', { params: { userId: 3 } });
  });

  it('逐局趋势默认 50 局，缺省返回空数组', async () => {
    expect(await getRoundTrend(3, 'all')).toEqual([]);
    expect(api.get).toHaveBeenCalledWith('/stats/round-trend', {
      params: { userId: 3, timeRange: 'all', limit: 50 },
    });

    await getRoundTrend(3, 'month', 12);
    expect(api.get).toHaveBeenLastCalledWith('/stats/round-trend', {
      params: { userId: 3, timeRange: 'month', limit: 12 },
    });
  });

  it('跨周期对比与训练包透传后端数据', async () => {
    api.get.mockImplementation((url: string) => {
      if (url === '/stats/training-pack') return Promise.resolve({ data: { data: null } });
      return Promise.resolve({ data: { data: { title: 't' } } });
    });

    expect(await getPeriodComparison(3, 'week')).toEqual({ title: 't' });
    expect(await getTrainingPack(3)).toBeNull();
    expect(api.get).toHaveBeenNthCalledWith(1, '/stats/period-comparison', {
      params: { userId: 3, period: 'week' },
    });
    expect(api.get).toHaveBeenNthCalledWith(2, '/stats/training-pack', { params: { userId: 3 } });
  });

  it('易错混淆对默认 5 条，无数据显示空数组', async () => {
    expect(await getTopKeyConfusions(3)).toEqual([]);
    expect(api.get).toHaveBeenCalledWith('/stats/key-confusion', {
      params: { userId: 3, limit: 5 },
    });
  });

  it('单局对比按 recordId 查询并透传', async () => {
    api.get.mockResolvedValueOnce({ data: { data: { recordId: 7 } } });

    expect(await getRoundComparison(7)).toEqual({ recordId: 7 });
    expect(api.get).toHaveBeenCalledWith('/stats/round-comparison', { params: { recordId: 7 } });
  });

  it('请求失败向上抛出，不吞异常', async () => {
    api.get.mockRejectedValueOnce(new Error('network down'));

    await expect(getUserCharacterStats()).rejects.toThrow('network down');
  });
});
