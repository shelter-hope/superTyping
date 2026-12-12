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

/** 密码校验通过但账号已启用 MFA：此时只返回短期挑战令牌，需再提交验证码。 */
export interface MfaChallenge {
  mfaRequired: true;
  mfaToken: string;
}

export type SignInResponse = AuthSession | MfaChallenge;

/** 识别登录响应是否为 MFA 第一步挑战。 */
export function isMfaChallenge(response: SignInResponse): response is MfaChallenge {
  return (response as MfaChallenge).mfaRequired === true;
}

/** 解析 JWT 载荷中的指定 claim；格式异常或缺失返回 undefined，调用方按 false 处理。 */
function readTokenClaim(accessToken: string, key: string): unknown {
  try {
    const payload = accessToken.split('.')[1];
    if (!payload) return undefined;
    // JWT 使用 base64url，atob 需要标准 base64 并补齐 padding
    const normalized = payload.replace(/-/g, '+').replace(/_/g, '/');
    const padded = normalized.padEnd(Math.ceil(normalized.length / 4) * 4, '=');
    const claims = JSON.parse(atob(padded)) as Record<string, unknown>;
    return claims[key];
  } catch {
    return undefined;
  }
}

/**
 * 从 access token 载荷解析「是否必须先改密」。
 * 后端对本项目的旧令牌不写该 claim，缺失一律按 false 处理；解析失败也返回 false，
 * 避免格式异常的 token 让前端误触发强制改密引导。
 */
export function isPasswordChangeRequired(accessToken: string): boolean {
  return readTokenClaim(accessToken, 'mustChangePassword') === true;
}

/** 角色被策略要求 MFA 但尚未绑定时后端会写入该 claim，过滤器只放行绑定与账号自助端点。 */
export function isMfaEnrollmentRequired(accessToken: string): boolean {
  return readTokenClaim(accessToken, 'mfaEnrollmentRequired') === true;
}

/** 双因素认证状态：required 表示当前角色被策略要求启用。 */
export interface MfaStatus {
  enabled: boolean;
  required: boolean;
  recoveryCodesRemaining: number;
}

export interface MfaSetup {
  secret: string;
  otpauthUri: string;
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

/**
 * 账号密码登录。
 * 返回联合类型：未启用 MFA 直接是会话；已启用时是 {mfaRequired, mfaToken}，需再调 verifyMfaRequest。
 */
export async function signInRequest(username: string, password: string): Promise<SignInResponse> {
  const response = await apiClient.post('/auth/login', { username, password });
  return response.data.data as SignInResponse;
}

/** 登录第二步：用挑战令牌 + TOTP/恢复码换取正式会话。 */
export async function verifyMfaRequest(mfaToken: string, code: string): Promise<AuthSession> {
  const response = await apiClient.post('/auth/mfa/login', { mfaToken, code });
  return response.data.data as AuthSession;
}

/** 读取当前账号 MFA 状态。 */
export async function fetchMfaStatus(): Promise<MfaStatus> {
  const response = await apiClient.get('/auth/mfa/status');
  return response.data.data as MfaStatus;
}

/** 生成 TOTP 密钥（未启用）；重复调用会覆盖上次未确认的密钥。 */
export async function beginMfaSetup(): Promise<MfaSetup> {
  const response = await apiClient.post('/auth/mfa/setup');
  return response.data.data as MfaSetup;
}

/** 校验认证器验证码后启用 MFA，返回仅展示一次的恢复码。 */
export async function enableMfa(code: string): Promise<string[]> {
  const response = await apiClient.post('/auth/mfa/enable', { code });
  return (response.data.data as { recoveryCodes: string[] }).recoveryCodes;
}

/** 停用 MFA：需要密码 + 当前验证码或一次性恢复码。 */
export async function disableMfa(password: string, code: string): Promise<void> {
  await apiClient.post('/auth/mfa/disable', { password, code });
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
