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
  beginMfaSetup,
  changePassword,
  deleteAccountRequest,
  disableMfa,
  enableMfa,
  fetchCurrentUser,
  fetchMfaStatus,
  getWsTicket,
  isMfaChallenge,
  isMfaEnrollmentRequired,
  isPasswordChangeRequired,
  resolveUserId,
  signInRequest,
  signOutRequest,
  signUpRequest,
  verifyMfaRequest,
  type SignInResponse,
} from '@/services/auth';

beforeEach(() => {
  Object.values(api).forEach((method) => method.mockReset());
  api.get.mockResolvedValue({ data: { data: undefined } });
  api.post.mockResolvedValue({ data: { data: undefined } });
  api.delete.mockResolvedValue({ data: { data: undefined } });
});

describe('resolveUserId', () => {
  it('优先取新接口的 userId', () => {
    expect(resolveUserId({ userId: 12, id: 34 })).toBe(12);
  });

  it('兼容旧接口的 id', () => {
    expect(resolveUserId({ id: 34 })).toBe(34);
  });

  it('两者都没有时返回 undefined', () => {
    expect(resolveUserId({ username: 'test' })).toBeUndefined();
  });

  it('非数字 id 视为缺失，避免拼出 /user/undefined', () => {
    expect(resolveUserId({ userId: '12' })).toBeUndefined();
  });
});

/** 构造仅含载荷的 base64url 令牌片段，用于验证 claim 解析。 */
function tokenWithClaims(claims: Record<string, unknown>): string {
  const payload = btoa(JSON.stringify(claims))
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '');
  return `header.${payload}.signature`;
}

describe('isPasswordChangeRequired', () => {
  it('claim 为 true 时返回 true', () => {
    expect(isPasswordChangeRequired(tokenWithClaims({ mustChangePassword: true }))).toBe(true);
  });

  it('缺少 claim 的旧令牌按无需改密处理', () => {
    expect(isPasswordChangeRequired(tokenWithClaims({ sub: '1' }))).toBe(false);
  });

  it('格式异常令牌返回 false 而不是抛错', () => {
    expect(isPasswordChangeRequired('not-a-jwt')).toBe(false);
  });
});

describe('isMfaEnrollmentRequired', () => {
  it('claim 为 true 时返回 true', () => {
    expect(isMfaEnrollmentRequired(tokenWithClaims({ mfaEnrollmentRequired: true }))).toBe(true);
  });

  it('缺少 claim 的旧令牌按未强制处理', () => {
    expect(isMfaEnrollmentRequired(tokenWithClaims({ sub: '1' }))).toBe(false);
  });

  it('格式异常令牌返回 false 而不是抛错', () => {
    expect(isMfaEnrollmentRequired('not-a-jwt')).toBe(false);
  });
});

describe('isMfaChallenge', () => {
  it('识别登录第一步的 MFA 挑战响应', () => {
    const challenge: SignInResponse = { mfaRequired: true, mfaToken: 'challenge' };
    expect(isMfaChallenge(challenge)).toBe(true);
  });

  it('普通会话响应不被误判为挑战', () => {
    const session: SignInResponse = {
      accessToken: 'access',
      refreshToken: 'refresh',
      user: { userId: 1, username: 'test', nickname: '测试', avatar: '', role: 'user' },
    };
    expect(isMfaChallenge(session)).toBe(false);
  });
});

describe('services/auth 登录与会话', () => {
  it('读取当前账号', async () => {
    api.get.mockResolvedValueOnce({ data: { data: { userId: 1, username: 'test' } } });

    expect(await fetchCurrentUser()).toEqual({ userId: 1, username: 'test' });
    expect(api.get).toHaveBeenCalledWith('/auth/me');
  });

  it('账号密码登录提交凭证', async () => {
    const session = { accessToken: 'a', user: { userId: 1 } };
    api.post.mockResolvedValueOnce({ data: { data: session } });

    expect(await signInRequest('test', 'pwd')).toEqual(session);
    expect(api.post).toHaveBeenCalledWith('/auth/login', { username: 'test', password: 'pwd' });
  });

  it('MFA 第二步用挑战令牌换会话', async () => {
    const session = { accessToken: 'a', user: { userId: 1 } };
    api.post.mockResolvedValueOnce({ data: { data: session } });

    expect(await verifyMfaRequest('challenge', '123456')).toEqual(session);
    expect(api.post).toHaveBeenCalledWith('/auth/mfa/login', {
      mfaToken: 'challenge',
      code: '123456',
    });
  });

  it('注册时昵称缺省使用用户名', async () => {
    await signUpRequest('test', 'pwd');
    expect(api.post).toHaveBeenLastCalledWith('/auth/signup', {
      username: 'test',
      password: 'pwd',
      nickname: 'test',
    });

    await signUpRequest('test', 'pwd', '雷霆');
    expect(api.post).toHaveBeenLastCalledWith('/auth/signup', {
      username: 'test',
      password: 'pwd',
      nickname: '雷霆',
    });
  });

  it('注销带 refreshToken 时才传查询参数', async () => {
    await signOutRequest('r-1');
    expect(api.post).toHaveBeenCalledWith('/auth/logout', null, {
      params: { refreshToken: 'r-1' },
    });

    await signOutRequest();
    expect(api.post).toHaveBeenLastCalledWith('/auth/logout', null, { params: undefined });
  });

  it('注销账号需密码与确认文本', async () => {
    await deleteAccountRequest('pwd', 'test');

    expect(api.delete).toHaveBeenCalledWith('/auth/account', {
      data: { password: 'pwd', confirmText: 'test' },
    });
  });

  it('修改密码仅在 data 严格为 true 时成功', async () => {
    api.post.mockResolvedValueOnce({ data: { data: true } });
    expect(await changePassword('old', 'new', 'new')).toBe(true);

    api.post.mockResolvedValueOnce({ data: { data: 1 } });
    expect(await changePassword('old', 'new', 'new')).toBe(false);

    expect(api.post).toHaveBeenLastCalledWith('/auth/change-password', {
      oldPassword: 'old',
      newPassword: 'new',
      confirmPassword: 'new',
    });
  });
});

describe('services/auth MFA 管理', () => {
  it('读取 MFA 状态', async () => {
    const status = { enabled: true, required: false, recoveryCodesRemaining: 8 };
    api.get.mockResolvedValueOnce({ data: { data: status } });

    expect(await fetchMfaStatus()).toEqual(status);
    expect(api.get).toHaveBeenCalledWith('/auth/mfa/status');
  });

  it('生成密钥与启用返回恢复码', async () => {
    const setup = { secret: 's', otpauthUri: 'otpauth://x' };
    api.post.mockResolvedValueOnce({ data: { data: setup } });
    expect(await beginMfaSetup()).toEqual(setup);
    expect(api.post).toHaveBeenCalledWith('/auth/mfa/setup');

    api.post.mockResolvedValueOnce({ data: { data: { recoveryCodes: ['a', 'b'] } } });
    expect(await enableMfa('123456')).toEqual(['a', 'b']);
    expect(api.post).toHaveBeenLastCalledWith('/auth/mfa/enable', { code: '123456' });
  });

  it('停用 MFA 提交密码与验证码', async () => {
    await disableMfa('pwd', '123456');

    expect(api.post).toHaveBeenCalledWith('/auth/mfa/disable', {
      password: 'pwd',
      code: '123456',
    });
  });

  it('WebSocket 握手票据取 data.ticket', async () => {
    api.post.mockResolvedValueOnce({ data: { data: { ticket: 'ws-1' } } });

    expect(await getWsTicket()).toBe('ws-1');
    expect(api.post).toHaveBeenCalledWith('/auth/tickets/ws');
  });
});
