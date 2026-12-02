// 路由守卫组件
import { Link, Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '@/contexts/AuthContext';
import { Loader2 } from 'lucide-react';

interface ProtectedRouteProps {
  children: React.ReactNode;
  requireAuth?: boolean;
  requireAdmin?: boolean;
}

export default function ProtectedRoute({
  children,
  requireAuth = false,
  requireAdmin = false,
}: ProtectedRouteProps) {
  const { user, loading, isAdmin } = useAuth();
  const location = useLocation();

  // 仅受保护路由等待认证加载；公开页直接渲染，避免登录页/首页双重加载态（F-16）
  if (loading && (requireAuth || requireAdmin)) {
    return (
      <div className="flex items-center justify-center min-h-screen">
        <Loader2 className="w-8 h-8 animate-spin text-primary" />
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
