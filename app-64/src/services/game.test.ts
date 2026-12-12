import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { GameMode } from '@/types/database';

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
  completeGameRound,
  createGameRecord,
  createGameSession,
  getAllGameRecords,
  getGameCharTypes,
  getGameRecommend,
  getLeaderboard,
  getLeaderboardByPeriod,
  getLeaderboardDetails,
  getNextRound,
  getUserBestRecord,
  getUserGameRecords,
  getUserRank,
  searchLeaderboard,
  updateGameCharTypes,
} from './game';

const MODE: GameMode = 'endless';

beforeEach(() => {
  Object.values(api).forEach((method) => method.mockReset());
  api.get.mockResolvedValue({ data: { data: undefined } });
  api.post.mockResolvedValue({ data: { data: undefined } });
  api.put.mockResolvedValue({ data: { data: undefined } });
});

describe('services/game 记录', () => {
  it('提交对局记录返回记录 id 与难度', async () => {
    api.post.mockResolvedValueOnce({ data: { data: { recordId: 5, currentDifficulty: 3 } } });

    const result = await createGameRecord({ gameMode: MODE } as never);

    expect(api.post).toHaveBeenCalledWith('/game/records', { gameMode: MODE });
    expect(result).toEqual({ recordId: 5, currentDifficulty: 3 });
    expect(await createGameRecord({} as never)).toBeNull();
  });

  it('历史记录默认 50 条，缺省空数组', async () => {
    expect(await getUserGameRecords(1)).toEqual([]);
    expect(api.get).toHaveBeenCalledWith('/game/records', { params: { userId: 1, limit: 50 } });

    await getUserGameRecords(1, 20);
    expect(api.get).toHaveBeenLastCalledWith('/game/records', { params: { userId: 1, limit: 20 } });
  });

  it('最佳记录按模式查询', async () => {
    api.get.mockResolvedValueOnce({ data: { data: { id: 9 } } });

    expect(await getUserBestRecord(1, MODE)).toEqual({ id: 9 });
    expect(api.get).toHaveBeenCalledWith('/game/best', { params: { userId: 1, mode: MODE } });
  });

  it('全部记录默认 100 条', async () => {
    await getAllGameRecords();

    expect(api.get).toHaveBeenCalledWith('/game/records', { params: { limit: 100 } });
  });
});

describe('services/game 配置与轮次', () => {
  it('推荐配置有模式时带参，无模式传空对象', async () => {
    api.get.mockResolvedValue({ data: { data: { summary: 's' } } });

    expect(await getGameRecommend(MODE)).toEqual({ summary: 's' });
    expect(await getGameRecommend()).toEqual({ summary: 's' });
    expect(api.get).toHaveBeenNthCalledWith(1, '/game/config/recommend', {
      params: { gameMode: MODE },
    });
    expect(api.get).toHaveBeenNthCalledWith(2, '/game/config/recommend', { params: {} });
  });

  it('创建对局会话提交模式', async () => {
    await createGameSession(MODE);

    expect(api.post).toHaveBeenCalledWith('/game/config/sessions', { gameMode: MODE });
  });

  it('下一轮仅在有值时携带会话与词库参数', async () => {
    await getNextRound(1, MODE);
    expect(api.get).toHaveBeenLastCalledWith('/game/config/next-round', {
      params: { roundNum: 1, gameMode: MODE },
    });

    await getNextRound(2, MODE, [3], [4, 5], 8);
    expect(api.get).toHaveBeenLastCalledWith('/game/config/next-round', {
      params: { roundNum: 2, gameMode: MODE, sessionId: 8, customDictIds: [3], systemDictIds: [4, 5] },
    });

    await getNextRound(3, MODE, [], [], 0);
    expect(api.get).toHaveBeenLastCalledWith('/game/config/next-round', {
      params: { roundNum: 3, gameMode: MODE, sessionId: 0 },
    });
  });

  it('下一轮无响应数据时返回空调整参数与空怪物列表', async () => {
    expect(await getNextRound(1, MODE)).toEqual({ adjustParam: {}, monsters: [] });
  });

  it('提交本轮结果到对应轮次路径', async () => {
    api.post.mockResolvedValueOnce({ data: { data: { roundId: 2 } } });

    expect(await completeGameRound(2, 8, 3, [{ targetStr: 'a' }])).toEqual({ roundId: 2 });
    expect(api.post).toHaveBeenCalledWith('/game/rounds/2/complete', {
      roundNum: 2,
      sessionId: 8,
      planVersion: 3,
      monsters: [{ targetStr: 'a' }],
    });
  });

  it('字符类型配置缺省返回当前模式', async () => {
    expect(await getGameCharTypes(MODE)).toEqual({ gameMode: MODE });
    expect(api.get).toHaveBeenCalledWith('/game/config/char-types', { params: { gameMode: MODE } });
  });

  it('更新字符类型仅在返回 true 时成功', async () => {
    api.put.mockResolvedValueOnce({ data: { data: true } });
    expect(await updateGameCharTypes(MODE, ['en'])).toBe(true);

    api.put.mockResolvedValueOnce({ data: { data: 'ok' } });
    expect(await updateGameCharTypes(MODE, ['en'])).toBe(false);
  });
});

describe('services/game 排行榜', () => {
  it('排行榜默认 50 条，缺省空数组', async () => {
    expect(await getLeaderboard(MODE)).toEqual([]);
    expect(api.get).toHaveBeenCalledWith('/leaderboard', { params: { mode: MODE, limit: 50 } });
  });

  it('个人排名取 rank，缺省 null', async () => {
    api.get.mockResolvedValueOnce({ data: { data: { rank: 12 } } });
    expect(await getUserRank(MODE)).toBe(12);

    api.get.mockResolvedValueOnce({ data: { data: null } });
    expect(await getUserRank(MODE)).toBeNull();
    expect(api.get).toHaveBeenLastCalledWith('/leaderboard/my-rank', { params: { mode: MODE } });
  });

  it('周期榜、搜索与详情携带各自参数', async () => {
    await getLeaderboardByPeriod(MODE, 'week');
    await searchLeaderboard('张', MODE);
    await getLeaderboardDetails(7, MODE);

    expect(api.get).toHaveBeenNthCalledWith(1, '/leaderboard/period', {
      params: { mode: MODE, period: 'week', limit: 50 },
    });
    expect(api.get).toHaveBeenNthCalledWith(2, '/leaderboard/search', {
      params: { keyword: '张', mode: MODE },
    });
    expect(api.get).toHaveBeenNthCalledWith(3, '/leaderboard/details', {
      params: { userId: 7, mode: MODE },
    });
  });
});
