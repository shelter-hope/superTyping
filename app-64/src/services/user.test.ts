import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { TrainingGoal, TrainingGoalInput } from '@/types/user';

const { api } = vi.hoisted(() => ({
  api: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    patch: vi.fn(),
    delete: vi.fn(),
  },
}));

vi.mock('@/db/client', () => ({ apiClient: api, LONG_REQUEST_TIMEOUT_MS: 60000 }));

import {
  getCurrentTrainingGoal,
  getProfile,
  getUserConfig,
  getUserStats,
  saveCurrentTrainingGoal,
  saveUserConfig,
  updateMyProfile,
  updateProfile,
  updateSoundSettings,
  uploadAvatar,
} from './user';

beforeEach(() => {
  Object.values(api).forEach((method) => method.mockReset());
  api.get.mockResolvedValue({ data: { data: undefined } });
  api.post.mockResolvedValue({ data: { data: undefined } });
  api.put.mockResolvedValue({ data: { data: undefined } });
  api.patch.mockResolvedValue({ data: { data: undefined } });
});

describe('services/user 资料', () => {
  it('按 id 读取资料，无数据返回 null', async () => {
    api.get.mockResolvedValueOnce({ data: { data: null } });
    expect(await getProfile(1)).toBeNull();
    expect(api.get).toHaveBeenCalledWith('/profiles/1');

    api.get.mockResolvedValueOnce({ data: { data: { userId: 1 } } });
    expect(await getProfile(1)).toEqual({ userId: 1 });
  });

  it('按 id 与当前用户两个更新入口', async () => {
    api.patch.mockResolvedValueOnce({ data: { data: { userId: 1 } } });
    expect(await updateProfile(1, { nickname: '雷霆' })).toEqual({ userId: 1 });
    expect(api.patch).toHaveBeenCalledWith('/profiles/1', { nickname: '雷霆' });

    await updateMyProfile({ signature: 'hi' });
    expect(api.patch).toHaveBeenLastCalledWith('/profiles/me', { signature: 'hi' });
  });

  it('上传头像使用 FormData 与长超时并返回地址', async () => {
    const file = new File(['img'], 'avatar.png');
    api.post.mockResolvedValueOnce({ data: { data: '/uploads/avatar.png' } });

    expect(await uploadAvatar(1, file)).toBe('/uploads/avatar.png');

    const [url, formData, options] = api.post.mock.calls[0];
    expect(url).toBe('/profiles/1/avatar');
    expect(formData).toBeInstanceOf(FormData);
    expect(formData.get('file')).toBe(file);
    expect(options).toEqual({
      headers: { 'Content-Type': 'multipart/form-data' },
      timeout: 60000,
    });
  });

  it('读取用户统计', async () => {
    api.get.mockResolvedValueOnce({ data: { data: { totalGames: 3 } } });

    expect(await getUserStats(1)).toEqual({ totalGames: 3 });
    expect(api.get).toHaveBeenCalledWith('/profiles/1/stats');
  });
});

describe('services/user 配置', () => {
  it('保存与读取用户配置', async () => {
    const config = { darkMode: true };
    api.post.mockResolvedValueOnce({ data: { data: config } });
    expect(await saveUserConfig(config)).toEqual(config);
    expect(api.post).toHaveBeenCalledWith('/user/config', config);

    api.get.mockResolvedValueOnce({ data: { data: config } });
    expect(await getUserConfig()).toEqual(config);
    expect(api.get).toHaveBeenCalledWith('/user/config');
  });

  it('更新音效开关', async () => {
    api.patch.mockResolvedValueOnce({ data: { data: true } });

    expect(await updateSoundSettings({ enabled: false })).toBe(true);
    expect(api.patch).toHaveBeenCalledWith('/user/sound-settings', { enabled: false });
  });
});

describe('services/user 训练目标', () => {
  const goal = { goalId: 1, periodType: 'WEEK', targetGames: 5 } as TrainingGoal;

  it('未设置时返回 null', async () => {
    expect(await getCurrentTrainingGoal()).toBeNull();
    expect(api.get).toHaveBeenCalledWith('/user/training-goals/current');
  });

  it('读取当前周期目标', async () => {
    api.get.mockResolvedValueOnce({ data: { data: goal } });

    expect(await getCurrentTrainingGoal()).toEqual(goal);
  });

  it('保存目标走 PUT', async () => {
    const input: TrainingGoalInput = { periodType: 'MONTH', targetGames: 20, targetAccuracy: 95 };
    api.put.mockResolvedValueOnce({ data: { data: goal } });

    expect(await saveCurrentTrainingGoal(input)).toEqual(goal);
    expect(api.put).toHaveBeenCalledWith('/user/training-goals/current', input);
  });
});
