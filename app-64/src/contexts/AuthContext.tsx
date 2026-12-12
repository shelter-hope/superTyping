// 认证上下文
import { createContext, useContext, useEffect, useState, type ReactNode } from 'react';
import { useNavigate } from 'react-router-dom';
import type { Profile } from '@/types/database';
import { getProfile } from '@/services/user';
import type { ApiError } from '@/db/client';
import { subscribeSessionExpired } from '@/db/sessionEvents';
import {
  fetchCurrentUser,
  isMfaChallenge,
  isMfaEnrollmentRequired,
  isPasswordChangeRequired,
  resolveUserId,
  signInRequest,
  signOutRequest,
  signUpRequest,
  verifyMfaRequest,
  type AuthSession,
} from '@/services/auth';
import { isAdminRole, isSuperAdminRole } from '@/features/auth/roles';

/** 登录第一步结果：mfaRequired 为 true 时尚未建立会话，需携带 mfaToken 完成二次校验。 */
export interface SignInResult {
  mfaRequired: boolean;
  mfaToken?: string;
  /** 角色要求 MFA 但尚未绑定时为 true，登录后应直接引导到设置页。 */
  mfaEnrollmentRequired?: boolean;
}

interface AuthContextType {
  user: Profile | null;
  profile: Profile | null;
  loading: boolean;
  signIn: (username: string, password: string) => Promise<SignInResult>;
  /** 登录第二步：挑战令牌 + 验证码/恢复码换取正式会话。 */
  verifyMfaSignIn: (mfaToken: string, code: string) => Promise<void>;
  signUp: (username: string, password: string, nickname?: string) => Promise<void>;
  signOut: () => Promise<void>;
  /** 任意后台管理员（超级管理员或三域管理员） */
  isAdmin: boolean;
  /** 超级管理员：可管理全部后台分区与角色分配 */
  isSuperAdmin: boolean;
  /** 是否必须先修改初始密码（后端已强制拦截业务接口，此处仅用于前端引导） */
  mustChangePassword: boolean;
  /** 角色策略要求启用 MFA 但当前账号尚未绑定（后端过滤器同样会拦截业务接口） */
  mfaEnrollmentRequired: boolean;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<Profile | null>(null);
  const [profile, setProfile] = useState<Profile | null>(null);
  const [mustChangePassword, setMustChangePassword] = useState(false);
  const [mfaEnrollmentRequired, setMfaEnrollmentRequired] = useState(false);
  const [loading, setLoading] = useState(true);
  const navigate = useNavigate();

  useEffect(() => {
    void checkSession();
  }, []);

  // 拦截器刷新失败会广播会话失效：同步清空用户并跳登录，避免继续以旧会话渲染（F-03）
  useEffect(() => {
    return subscribeSessionExpired(() => {
      setUser(null);
      setProfile(null);
      setMustChangePassword(false);
      setMfaEnrollmentRequired(false);
      setLoading(false);
      const { pathname, search } = window.location;
      if (pathname !== '/login') {
        navigate('/login', { replace: true, state: { from: pathname + search } });
      }
    });
  }, [navigate]);

  async function checkSession() {
    const token = localStorage.getItem('auth_token');
    if (token) {
      try {
        // 先按本地 token 恢复受限标记：即使资料接口被强制改密/MFA 拦截，也能正确进入引导页
        setMustChangePassword(isPasswordChangeRequired(token));
        setMfaEnrollmentRequired(isMfaEnrollmentRequired(token));
        const account = await fetchCurrentUser();
        // /auth/me 返回 AuthUser（基础字段），可直接作为首屏 Profile（可选字段留空后续补全）
        setUser(account);
        setProfile(account);

        const userId = resolveUserId(account);
        if (userId) {
          await loadProfile(userId);
        } else {
          console.error('账号数据缺少 userId:', account);
        }
      } catch (error) {
        const apiError = error as ApiError;
        console.error('会话检查失败:', apiError.message);
        if (apiError.code === 401) {
          localStorage.removeItem('auth_token');
          localStorage.removeItem('refresh_token');
        }
        setUser(null);
        setProfile(null);
        setMustChangePassword(false);
        setMfaEnrollmentRequired(false);
      }
    }
    setLoading(false);
  }

  async function loadProfile(userId: number) {
    try {
      const profileData = await getProfile(userId);
      if (profileData) {
        setProfile(profileData);
        // 更新 user 以保持一致
        setUser(profileData);
      }
    } catch (error) {
      console.error('加载用户信息失败:', error);
      // 注意：这里不应该把 user/profile 置空，因为我们已经有基本信息了
    }
  }

  /** 写入会话并返回账号 id（token 的存储只在这里做）。 */
  function applySession(session: AuthSession): number | undefined {
    localStorage.setItem('auth_token', session.accessToken);
    if (session.refreshToken) {
      localStorage.setItem('refresh_token', session.refreshToken);
    }
    const initialProfile = session.user;
    setUser(initialProfile);
    setProfile(initialProfile);
    // 后端响应字段优先；缺失时回退解析 token，兼容旧响应
    setMustChangePassword(session.mustChangePassword ?? isPasswordChangeRequired(session.accessToken));
    setMfaEnrollmentRequired(isMfaEnrollmentRequired(session.accessToken));
    return resolveUserId(session.user);
  }

  async function signIn(username: string, password: string): Promise<SignInResult> {
    try {
      const response = await signInRequest(username, password);
      if (isMfaChallenge(response)) {
        // 第一步不建立会话：不写 localStorage，只把短期挑战令牌交给登录页
        return { mfaRequired: true, mfaToken: response.mfaToken };
      }
      const userId = applySession(response);
      if (userId) {
        await loadProfile(userId);
      }
      return {
        mfaRequired: false,
        mfaEnrollmentRequired: isMfaEnrollmentRequired(response.accessToken),
      };
    } catch (error) {
      const apiError = error as ApiError;
      throw new Error(apiError.message || '登录失败');
    }
  }

  async function verifyMfaSignIn(mfaToken: string, code: string) {
    try {
      const session = await verifyMfaRequest(mfaToken, code);
      const userId = applySession(session);
      if (userId) {
        await loadProfile(userId);
      }
    } catch (error) {
      const apiError = error as ApiError;
      throw new Error(apiError.message || '验证码错误或已过期');
    }
  }

  async function signUp(username: string, password: string, nickname?: string) {
    if (!/^[a-zA-Z0-9_]+$/.test(username)) {
      throw new Error('用户名只能包含字母、数字和下划线');
    }

    try {
      const session = await signUpRequest(username, password, nickname);
      const userId = applySession(session);
      if (userId) {
        await loadProfile(userId);
      }
    } catch (error) {
      const apiError = error as ApiError;
      throw new Error(apiError.message || '注册失败');
    }
  }

  async function signOut() {
    const refreshToken = localStorage.getItem('refresh_token');
    try {
      await signOutRequest(refreshToken);
    } finally {
      localStorage.removeItem('auth_token');
      localStorage.removeItem('refresh_token');
      setUser(null);
      setProfile(null);
      setMustChangePassword(false);
      setMfaEnrollmentRequired(false);
    }
  }

  const isAdmin = isAdminRole(profile?.role);
  const isSuperAdmin = isSuperAdminRole(profile?.role);

  return (
    <AuthContext.Provider
      value={{
        user,
        profile,
        loading,
        signIn,
        verifyMfaSignIn,
        signUp,
        signOut,
        isAdmin,
        isSuperAdmin,
        mustChangePassword,
        mfaEnrollmentRequired,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (context === undefined) {
    throw new Error('useAuth必须在AuthProvider内部使用');
  }
  return context;
}
