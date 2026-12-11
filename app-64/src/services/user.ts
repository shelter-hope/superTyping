/**
 * user 域 HTTP 封装：仅通过 db/client 的 apiClient 访问后端。
 */
import { apiClient, LONG_REQUEST_TIMEOUT_MS } from '@/db/client';
import type { Profile } from '@/types/database';
import type { TrainingGoal, TrainingGoalInput } from '@/types/user';

export async function getProfile(userId: number): Promise<Profile | null> {
  const response = await apiClient.get(`/profiles/${userId}`);
  return response.data.data;
}

export async function updateProfile(userId: number, updates: Partial<Profile>): Promise<Profile> {
  const response = await apiClient.patch(`/profiles/${userId}`, updates);
  return response.data.data;
}

export async function updateMyProfile(updates: Partial<Profile>): Promise<Profile> {
  const response = await apiClient.patch('/profiles/me', updates);
  return response.data.data;
}

export async function uploadAvatar(userId: number, file: File): Promise<string> {
  const formData = new FormData();
  formData.append('file', file);
  const response = await apiClient.post(`/profiles/${userId}/avatar`, formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: LONG_REQUEST_TIMEOUT_MS,
  });
  return response.data.data;
}

export interface UserStats {
  userId: number;
  username: string;
  totalGames: number;
  averageAccuracy: number;
  totalWordsTyped: number;
  totalCharactersTyped: number;
  bestScore: number;
  bestGameMode: string;
  ranking: number;
}

export async function getUserStats(userId: number): Promise<UserStats> {
  const response = await apiClient.get(`/profiles/${userId}/stats`);
  return response.data.data;
}

export async function saveUserConfig(config: any): Promise<any> {
  const response = await apiClient.post('/user/config', config);
  return response.data.data;
}

export async function getUserConfig(): Promise<any> {
  const response = await apiClient.get('/user/config');
  return response.data.data;
}

export async function updateSoundSettings(settings: { enabled: boolean }): Promise<boolean> {
  const response = await apiClient.patch('/user/sound-settings', settings);
  return response.data.data;
}

/** 读取当前自然周 / 自然月的训练目标与进度；未设置时返回 null。 */
export async function getCurrentTrainingGoal(): Promise<TrainingGoal | null> {
  const response = await apiClient.get('/user/training-goals/current');
  return response.data.data ?? null;
}

/** 设置 / 覆盖当前周期训练目标（同周期重复提交只更新目标值）。 */
export async function saveCurrentTrainingGoal(input: TrainingGoalInput): Promise<TrainingGoal> {
  const response = await apiClient.put('/user/training-goals/current', input);
  return response.data.data;
}
