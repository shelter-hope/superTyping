/**
 * stats 域 HTTP 封装：仅通过 db/client 的 apiClient 访问后端。
 */
import { apiClient } from '@/db/client';
import type { CharacterStat } from '@/types/database';

export async function updateCharacterStat(
  character: string,
  isCorrect: boolean
): Promise<void> {
  await apiClient.post('/stats/character/batch', {
    updates: [{ charValue: character, isCorrect }]
  });
}

export async function updateCharacterStatsBatch(
  updates: Array<{ charValue: string; isCorrect: boolean }>
): Promise<void> {
  await apiClient.post('/stats/character/batch', { updates });
}

/** 字符统计按认证上下文取当前用户，后端不接受 userId。 */
export async function getUserCharacterStats(): Promise<CharacterStat[]> {
  const response = await apiClient.get('/stats/character');
  return response.data.data || [];
}

export async function getWeakCharacters(limit = 10): Promise<CharacterStat[]> {
  const response = await apiClient.get('/stats/character/weak', {
    params: { limit }
  });
  return response.data.data || [];
}

export async function getMostErrorCharacters(limit = 10): Promise<CharacterStat[]> {
  const response = await apiClient.get('/stats/character/weak', {
    params: { limit }
  });
  return response.data.data || [];
}

export async function analyzeTypingBehavior(userId: number): Promise<any> {
  const response = await apiClient.get(`/stats/typing-behavior/${userId}`);
  return response.data.data;
}

export async function getProgressTrend(userId: number, period: 'week' | 'month' | 'year'): Promise<any> {
  const response = await apiClient.get('/stats/progress-trend', {
    params: { userId, period }
  });
  return response.data.data;
}

export async function getTrainingSuggestions(userId: number): Promise<any> {
  const response = await apiClient.get(`/stats/training-suggestions/${userId}`);
  return response.data.data;
}

export async function getTrendData(userId: number, timeRange: 'all' | 'year' | 'month' | 'week' | '3days'): Promise<any> {
  const response = await apiClient.get('/stats/trend', {
    params: { userId, timeRange }
  });
  return response.data.data;
}

/** 单局趋势点（GET /stats/round-trend），字段与后端 RoundTrendPointDTO 对齐 */
export interface RoundTrendPoint {
  recordId?: number;
  /** 对局结束时间，ISO-8601（UTC），展示前需按本地时区格式化 */
  playedAt?: string;
  gameMode?: string;
  avgSpeed?: number;
  peakSpeed?: number;
  avgAccuracy?: number;
  peakAccuracy?: number;
  errorCount?: number;
}

/** 逐局序列：按时间范围取最近 limit 局（后端已按时间升序返回），仅本人可查 */
export async function getRoundTrend(
  userId: number,
  timeRange: 'all' | 'year' | 'month' | 'week' | '3days',
  limit = 50
): Promise<RoundTrendPoint[]> {
  const response = await apiClient.get('/stats/round-trend', {
    params: { userId, timeRange, limit }
  });
  return response.data.data || [];
}

export async function getSpeedTrend(userId: number, timeRange: 'all' | 'year' | 'month' | 'week' | '3days'): Promise<any> {
  const response = await apiClient.get('/stats/speed-trend', {
    params: { userId, timeRange }
  });
  return response.data.data;
}

export async function getAccuracyTrend(userId: number, timeRange: 'all' | 'year' | 'month' | 'week' | '3days'): Promise<any> {
  const response = await apiClient.get('/stats/accuracy-trend', {
    params: { userId, timeRange }
  });
  return response.data.data;
}

export async function getErrorComparison(userId: number): Promise<any> {
  const response = await apiClient.get('/stats/error-comparison', {
    params: { userId }
  });
  return response.data.data;
}

/** 一个「本该打 A 却打成 B」的混淆对（个人页回看用） */
export interface KeyConfusionPair {
  expectedChar: string;
  typedChar: string;
  count: number;
}

/** 取本人最强的若干混淆对，按累计次数降序 */
export async function getTopKeyConfusions(userId: number, limit = 5): Promise<KeyConfusionPair[]> {
  const response = await apiClient.get('/stats/key-confusion', {
    params: { userId, limit }
  });
  return response.data.data || [];
}