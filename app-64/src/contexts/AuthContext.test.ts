// @vitest-environment jsdom
/**
 * AuthContext 单测：会话恢复、401 清理、登录/注册/MFA 分支、登出兜底与会话失效广播。
 */
import { act, cleanup, renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const navigate = vi.hoisted(() => vi.fn());
const expiredListeners = vi.hoisted(() => [] as Array<() => void>);
const unsubscribe = vi.hoisted(() => vi.fn());
const mocks = vi.hoisted(() => ({
  fetchCurrentUser: vi.fn(),
  isMfaChallenge: vi.fn(),
  isMfaEnrollmentRequired: vi.fn(),
  isPasswordChangeRequired: vi.fn(),
  resolveUserId: vi.fn(),
  signInRequest: vi.fn(),
  signOutRequest: vi.fn(),
  signUpRequest: vi.fn(),
  verifyMfaRequest: vi.fn(),
  getProfile: vi.fn(),
}));

vi.mock('react-router-dom', () => ({ useNavigate: () => navigate }));
vi.mock('@/db/sessionEvents', () => ({
  subscribeSessionExpired: (listener: () => void) => {
    expiredListeners.push(listener);
    return unsubscribe;
  },
}));
vi.mock('@/services/user', () => ({ getProfile: mocks.getProfile }));
vi.mock('@/services/auth', () => ({
  fetchCurrentUser: mocks.fetchCurrentUser,
  isMfaChallenge: mocks.isMfaChallenge,
  isMfaEnrollmentRequired: mocks.isMfaEnrollmentRequired,
  isPasswordChangeRequired: mocks.isPasswordChangeRequired,
  resolveUserId: mocks.resolveUserId,
  signInRequest: mocks.signInRequest,
  signOutRequest: mocks.signOutRequest,
  signUpRequest: mocks.signUpRequest,
  verifyMfaRequest: mocks.verifyMfaRequest,
}));

import { AuthProvider, useAuth } from './AuthContext';

const account = { userId: 5, username: 'alice', role: 'user' };
const fullProfile = { ...account, nickname: '爱丽丝', avatar: '' };

function renderAuth() {
  return renderHook(() => useAuth(), { wrapper: AuthProvider });
}

beforeEach(() => {
  localStorage.clear();
  vi.clearAllMocks();
  expiredListeners.length = 0;
  mocks.isMfaChallenge.mockImplementation((response: object) => 'mfaToken' in response);
  mocks.isMfaEnrollmentRequired.mockReturnValue(false);
  mocks.isPasswordChangeRequired.mockReturnValue(false);
  mocks.resolveUserId.mockImplementation((value: { userId?: number } | null) => value?.userId);
  mocks.getProfile.mockResolvedValue(fullProfile);
  mocks.fetchCurrentUser.mockResolvedValue(account);
});

afterEach(cleanup);

describe('contexts AuthProvider', () => {
  it('无本地 token 时直接结束 loading', async () => {
    const { result } = renderAuth();
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.user).toBeNull();
    expect(mocks.fetchCurrentUser).not.toHaveBeenCalled();
  });

  it('有 token 时恢复账号与资料，并回填强制改密/MFA 标记', async () => {
    localStorage.setItem('auth_token', 'token');
    mocks.fetchCurrentUser.mockResolvedValueOnce(account);
    mocks.isPasswordChangeRequired.mockReturnValue(true);
    mocks.isMfaEnrollmentRequired.mockReturnValue(true);

    const { result } = renderAuth();
    await waitFor(() => expect(result.current.loading).toBe(false));

    expect(result.current.user).toEqual(fullProfile);
    expect(result.current.profile).toEqual(fullProfile);
    expect(result.current.mustChangePassword).toBe(true);
    expect(result.current.mfaEnrollmentRequired).toBe(true);
    expect(mocks.getProfile).toHaveBeenCalledWith(5);
  });

  it('会话检查 401 时清理本地 token', async () => {
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    localStorage.setItem('auth_token', 'token');
    localStorage.setItem('refresh_token', 'refresh');
    mocks.fetchCurrentUser.mockRejectedValueOnce({ code: 401, message: 'expired' });

    const { result } = renderAuth();
    await waitFor(() => expect(result.current.loading).toBe(false));

    expect(localStorage.getItem('auth_token')).toBeNull();
    expect(localStorage.getItem('refresh_token')).toBeNull();
    expect(result.current.user).toBeNull();
    errorSpy.mockRestore();
  });

  it('登录成功写入会话并加载资料', async () => {
    mocks.signInRequest.mockResolvedValueOnce({
      accessToken: 'access',
      refreshToken: 'refresh',
      user: account,
      mustChangePassword: false,
    });

    const { result } = renderAuth();
    await waitFor(() => expect(result.current.loading).toBe(false));

    let outcome: { mfaRequired: boolean; mfaEnrollmentRequired?: boolean } | undefined;
    await act(async () => {
      outcome = await result.current.signIn('alice', 'secret');
    });

    expect(outcome).toEqual({ mfaRequired: false, mfaEnrollmentRequired: false });
    expect(localStorage.getItem('auth_token')).toBe('access');
    expect(localStorage.getItem('refresh_token')).toBe('refresh');
    expect(result.current.user).toEqual(fullProfile);
  });

  it('登录返回 MFA 挑战时不写入会话', async () => {
    mocks.signInRequest.mockResolvedValueOnce({ mfaToken: 'challenge' });

    const { result } = renderAuth();
    await waitFor(() => expect(result.current.loading).toBe(false));

    let outcome: { mfaRequired: boolean; mfaToken?: string } | undefined;
    await act(async () => {
      outcome = await result.current.signIn('alice', 'secret');
    });
    expect(outcome).toEqual({ mfaRequired: true, mfaToken: 'challenge' });
    expect(localStorage.getItem('auth_token')).toBeNull();
  });

  it('登录失败透出后端错误信息', async () => {
    mocks.signInRequest.mockRejectedValueOnce({ message: '账号或密码错误' });
    const { result } = renderAuth();
    await waitFor(() => expect(result.current.loading).toBe(false));

    await expect(result.current.signIn('alice', 'bad')).rejects.toThrow('账号或密码错误');
  });

  it('MFA 二次验证成功建立会话，失败透出提示', async () => {
    mocks.verifyMfaRequest.mockResolvedValueOnce({
      accessToken: 'mfa-access',
      user: account,
      mustChangePassword: false,
    });
    const { result } = renderAuth();
    await waitFor(() => expect(result.current.loading).toBe(false));

    await act(async () => {
      await result.current.verifyMfaSignIn('challenge', '123456');
    });
    expect(localStorage.getItem('auth_token')).toBe('mfa-access');

    mocks.verifyMfaRequest.mockRejectedValueOnce({ message: '验证码已过期' });
    await expect(result.current.verifyMfaSignIn('challenge', '000000')).rejects.toThrow('验证码已过期');
  });

  it('注册校验用户名格式与错误信息', async () => {
    const { result } = renderAuth();
    await waitFor(() => expect(result.current.loading).toBe(false));

    await expect(result.current.signUp('非法 名称', 'secret')).rejects.toThrow('用户名只能包含字母、数字和下划线');

    mocks.signUpRequest.mockResolvedValueOnce({
      accessToken: 'new-access',
      user: account,
      mustChangePassword: false,
    });
    await act(async () => {
      await result.current.signUp('new_user', 'secret', '昵称');
    });
    expect(mocks.signUpRequest).toHaveBeenCalledWith('new_user', 'secret', '昵称');
    expect(localStorage.getItem('auth_token')).toBe('new-access');

    mocks.signUpRequest.mockRejectedValueOnce({ message: '用户名已存在' });
    await expect(result.current.signUp('dup', 'secret')).rejects.toThrow('用户名已存在');
  });

  it('登出即使请求失败也清理本地状态', async () => {
    localStorage.setItem('auth_token', 'access');
    localStorage.setItem('refresh_token', 'refresh');
    mocks.signOutRequest.mockRejectedValueOnce(new Error('network'));
    const { result } = renderAuth();
    await waitFor(() => expect(result.current.loading).toBe(false));

    await act(async () => {
      await expect(result.current.signOut()).rejects.toThrow('network');
    });
    expect(localStorage.getItem('auth_token')).toBeNull();
    expect(result.current.user).toBeNull();
  });

  it('会话失效广播清空用户并跳转登录页', async () => {
    mocks.fetchCurrentUser.mockResolvedValueOnce(account);
    localStorage.setItem('auth_token', 'token');
    const { result } = renderAuth();
    await waitFor(() => expect(result.current.user).not.toBeNull());

    act(() => expiredListeners.forEach((listener) => listener()));
    expect(result.current.user).toBeNull();
    expect(result.current.loading).toBe(false);
    expect(navigate).toHaveBeenCalledWith('/login', { replace: true, state: { from: '/' } });
  });

  it('useAuth 在 Provider 外使用时抛错', () => {
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    expect(() => renderHook(() => useAuth())).toThrow('useAuth必须在AuthProvider内部使用');
    errorSpy.mockRestore();
  });
});
