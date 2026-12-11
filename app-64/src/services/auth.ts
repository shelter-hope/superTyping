/**
 * auth 域 HTTP 封装：仅通过 db/client 的 apiClient 访问后端。
 */
import { apiClient } from '@/db/client';
import type { Profile } from '@/types/database';

/** 登录态基础账号信息（/auth/me 与登录/注册响应），不等同于完整 Profile。 */
export type AuthUser = Pick<Profile, 'userId' | 'username' | 'nickname' | 'avatar' | 'role'>;

/** 登录/注册成功后返回的会话数据；token 由调用方写入本地存储。 */
export interface AuthSession {
  accessToken: string;
  refreshToken?: string | null;
  /** 是否必须先修改密码（首次登录 / 仍在使用默认口令） */
  mustChangePassword?: boolean;
  user: AuthUser;
}

/**
 * 从 access token 载荷解析「是否必须先改密」。
 * 后端对本项目的旧令牌不写该 claim，缺失一律按 false 处理；解析失败也返回 false，
 * 避免格式异常的 token 让前端误触发强制改密引导。
 */
export function isPasswordChangeRequired(accessToken: string): boolean {
  try {
    const payload = accessToken.split('.')[1];
    if (!payload) return false;
    // JWT 使用 base64url，atob 需要标准 base64 并补齐 padding
    const normalized = payload.replace(/-/g, '+').replace(/_/g, '/');
    const padded = normalized.padEnd(Math.ceil(normalized.length / 4) * 4, '=');
    const claims = JSON.parse(atob(padded)) as { mustChangePassword?: unknown };
    return claims.mustChangePassword === true;
  } catch {
    return false;
  }
}

/** 账号信息有的接口返回 userId、有的返回 id，统一在这里取值。 */
export function resolveUserId(user: unknown): number | undefined {
  if (!user || typeof user !== 'object') return undefined;
  const record = user as { userId?: unknown; id?: unknown };
  const raw = record.userId ?? record.id;
  return typeof raw === 'number' ? raw : undefined;
}

/** 读取当前登录账号（/auth/me）。 */
export async function fetchCurrentUser(): Promise<AuthUser> {
  const response = await apiClient.get('/auth/me');
  return response.data.data as AuthUser;
}

/** 账号密码登录。 */
export async function signInRequest(username: string, password: string): Promise<AuthSession> {
  const response = await apiClient.post('/auth/login', { username, password });
  return response.data.data as AuthSession;
}

/** 注册并直接拿到会话。 */
export async function signUpRequest(
  username: string,
  password: string,
  nickname?: string
): Promise<AuthSession> {
  const response = await apiClient.post('/auth/signup', {
    username,
    password,
    nickname: nickname || username,
  });
  return response.data.data as AuthSession;
}

/** 注销当前会话；失败也不影响本地清理，所以调用方放在 finally 里。 */
export async function signOutRequest(refreshToken?: string | null): Promise<void> {
  await apiClient.post('/auth/logout', null, {
    params: refreshToken ? { refreshToken } : undefined,
  });
}

/** 获取 IM WebSocket 一次性握手票据（30 秒有效、单次消费），避免长效 token 出现在 WS URL 中。 */
export async function getWsTicket(): Promise<string> {
  // 票据签发归属 auth-svc，端点响应形状（{ticket}）保持不变
  const response = await apiClient.post('/auth/tickets/ws');
  return response.data.data.ticket;
}

/**
 * 注销账号：必须提供当前密码与用户名确认。
 * 成功后后端删除全部个人数据并吊销该用户所有令牌，调用方需清理本地登录态。
 */
export async function deleteAccountRequest(password: string, confirmText: string): Promise<void> {
  await apiClient.delete('/auth/account', { data: { password, confirmText } });
}

export async function changePassword(
  oldPassword: string,
  newPassword: string,
  confirmPassword: string
): Promise<boolean> {
  const response = await apiClient.post('/auth/change-password', {
    oldPassword,
    newPassword,
    confirmPassword,
  });
  return response.data.data === true;
}
