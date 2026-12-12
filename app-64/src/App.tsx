import { Suspense, useEffect, useSyncExternalStore } from 'react';
import { BrowserRouter as Router, Routes, Route, useLocation, matchRoutes } from 'react-router-dom';
import { AuthProvider } from '@/contexts/AuthContext';
import { GameConfigProvider } from '@/contexts/GameConfigContext';
import { Toaster } from '@/components/ui/toaster';
import Header from '@/components/common/Header';
import AppNav from '@/components/common/AppNav';
import Footer from '@/components/common/Footer';
import ProtectedRoute from '@/components/common/ProtectedRoute';
import routes from './routes';
import { SoundPreferenceSync } from '@/features/settings/SoundPreferenceSync';
import { findAppByPath } from '@/workbench/registry';
import {
  getRemoteAppsVersion,
  loadRemoteApps,
  subscribeRemoteApps,
} from '@/workbench/registry.remote';
import { useAppLifecycle } from '@/workbench/useAppLifecycle';
import { useAuth } from '@/contexts/AuthContext';

function LoadingFallback() {
  return (
    <div className="flex min-h-[60vh] flex-col items-center justify-center gap-4">
      <p className="label-mono text-[12px]">加载中</p>
      <span className="h-[1px] w-24 overflow-hidden bg-border">
        <span className="block h-full w-1/3 animate-loading-sweep bg-foreground" />
      </span>
    </div>
  );
}

function AppShell() {
  const location = useLocation();
  const { user } = useAuth();
  // 远程清单版本订阅：仅用于驱动重渲染（路由表与启动台宫格在渲染期重新读取）
  useSyncExternalStore(subscribeRemoteApps, getRemoteAppsVersion);
  // 登录态变化时刷新远程应用清单；失败/未登录由 loadRemoteApps 降级为静态视图
  useEffect(() => {
    void loadRemoteApps({ user });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [user?.userId]);
  // 工作台生命周期接线：按当前路由解析所属应用，进入/离开 basePath 驱动钩子；
  // 未声明 lifecycle 的应用在此零行为（现有应用零改动的前提）
  useAppLifecycle(findAppByPath(location.pathname));
  // 沉浸式页面（对局、聊天）由路由配置声明，按当前匹配到的路由判定，避免路径子串误伤（F-15）
  const matches = matchRoutes(
    routes.map((route) => ({ path: route.path, handle: { immersive: route.immersive } })),
    location.pathname
  );
  const deepest = matches?.[matches.length - 1];
  const immersive = Boolean(deepest?.route.handle?.immersive);

  return (
    <div className="flex min-h-screen flex-col">
      <Header />
      {!immersive && <AppNav />}
      <main className="flex-grow">
        <Suspense fallback={<LoadingFallback />}>
          <Routes>
            {routes.map((route) => {
              const Element = route.element;
              return (
                <Route
                  key={route.path}
                  path={route.path}
                  element={
                    <ProtectedRoute
                      requireAuth={route.requireAuth}
                      requireAdmin={route.requireAdmin}
                    >
                      <Element />
                    </ProtectedRoute>
                  }
                />
              );
            })}
          </Routes>
        </Suspense>
      </main>
      {!immersive && <Footer />}
    </div>
  );
}

function App() {
  return (
    <Router>
      <AuthProvider>
        <GameConfigProvider>
          <SoundPreferenceSync />
          <AppShell />
          <Toaster />
        </GameConfigProvider>
      </AuthProvider>
    </Router>
  );
}

export default App;
