// 路由守卫组件
import { Link, Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '@/contexts/AuthContext';
import { Loader2 } from 'lucide-react';

interface ProtectedRouteProps {
  children: React.ReactNode;
  requireAuth?: boolean;
  requireAdmin?: boolean;
}

/** 强制改密与强制启用 MFA 期间仍可访问的页面：设置页（含应用内别名）与登录/注册页。 */
const SECURITY_SETUP_ALLOWED_PATHS = [
  '/settings',
  '/apps/settings',
  '/apps/typing/settings',
  '/login',
  '/register',
];

export default function ProtectedRoute({
  children,
  requireAuth = false,
  requireAdmin = false,
}: ProtectedRouteProps) {
  const { user, loading, isAdmin, mustChangePassword, mfaEnrollmentRequired, signOut } = useAuth();
  const location = useLocation();

  // 仅受保护路由等待认证加载；公开页直接渲染，避免登录页/首页双重加载态（F-16）
  if (loading && (requireAuth || requireAdmin)) {
    return (
      <div className="flex items-center justify-center min-h-screen">
        <Loader2 className="w-8 h-8 animate-spin text-primary" />
      </div>
    );
  }

  // 首次登录 / 默认口令：除设置页与登录注册外一律引导改密（后端过滤器同样会拦截业务接口）
  if (user && mustChangePassword && !SECURITY_SETUP_ALLOWED_PATHS.includes(location.pathname)) {
    return (
      <div className="flex min-h-[50vh] flex-col items-center justify-center gap-3 px-6 text-center">
        <p className="label-mono text-[12px] text-muted-foreground">403 · PASSWORD CHANGE REQUIRED</p>
        <p className="display-serif text-[18px]">首次登录需要先修改初始密码</p>
        <p className="max-w-sm text-[13px] leading-[1.8] text-muted-foreground">
          当前账号仍在使用初始默认密码。为保障账号安全，请先在设置页设置新密码，再用新密码重新登录。
        </p>
        <div className="mt-1 flex items-center gap-4">
          <Link to="/settings" className="text-[13px] underline underline-offset-4">
            前往设置修改密码
          </Link>
          <button
            type="button"
            onClick={() => void signOut()}
            className="text-[13px] text-muted-foreground underline underline-offset-4"
          >
            退出登录
          </button>
        </div>
      </div>
    );
  }

  // 角色被策略要求启用 MFA：引导到设置页绑定，后端过滤器同样只放行绑定流程与账号自助端点
  if (user && mfaEnrollmentRequired && !SECURITY_SETUP_ALLOWED_PATHS.includes(location.pathname)) {
    return (
      <div className="flex min-h-[50vh] flex-col items-center justify-center gap-3 px-6 text-center">
        <p className="label-mono text-[12px] text-muted-foreground">403 · MFA ENROLLMENT REQUIRED</p>
        <p className="display-serif text-[18px]">当前角色要求启用双因素认证</p>
        <p className="max-w-sm text-[13px] leading-[1.8] text-muted-foreground">
          为保障管理账号安全，请先在设置页绑定认证器 App。启用成功后需要重新登录，验证码将作为登录第二步。
        </p>
        <div className="mt-1 flex items-center gap-4">
          <Link to="/settings" className="text-[13px] underline underline-offset-4">
            前往设置启用双因素认证
          </Link>
          <button
            type="button"
            onClick={() => void signOut()}
            className="text-[13px] text-muted-foreground underline underline-offset-4"
          >
            退出登录
          </button>
        </div>
      </div>
    );
  }

  if (requireAuth && !user) {
    // 记录来源地址，登录成功后回跳深链（F-08）
    return (
      <Navigate
        to="/login"
        replace
        state={{ from: location.pathname + location.search }}
      />
    );
  }

  if (requireAdmin && !isAdmin) {
    // 已登录但无管理员权限：给出明确提示，避免静默跳首页让人误以为页面不存在
    return (
      <div className="flex min-h-[50vh] flex-col items-center justify-center gap-3 text-center">
        <p className="label-mono text-[12px] text-muted-foreground">403 · FORBIDDEN</p>
        <p className="display-serif text-[18px]">当前账号没有管理员权限</p>
        <Link to="/" className="text-[13px] underline underline-offset-4">
          返回首页
        </Link>
      </div>
    );
  }

  return <>{children}</>;
}
