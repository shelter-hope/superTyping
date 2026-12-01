/**
 * 应用生命周期：路由进入 manifest.basePath 时触发 onActivate，离开时先执行
 * onActivate 返回的清理函数、再调 onDeactivate（顺序由 types.ts 协议冻结）。
 * 框架级接线由 AppShell 完成，各应用未声明 lifecycle 时零行为、零改动。
 */
import { useEffect } from 'react';
import { useAuth } from '@/contexts/AuthContext';
import type { AppRuntimeCtx, WorkbenchAppManifest } from './types';

/**
 * 进入应用的执行器（纯函数，可脱离 React 单测）：
 * 调 onActivate 并返回「组合清理函数」（activate 清理 → onDeactivate），
 * 由 React effect 在离开应用/组件卸载时调用。
 */
export function activateApp(manifest: WorkbenchAppManifest, ctx: AppRuntimeCtx): () => void {
  const { onActivate, onDeactivate } = manifest.lifecycle ?? {};
  let cleanup: void | (() => void);
  if (onActivate) {
    try {
      cleanup = onActivate(ctx);
    } catch (error) {
      // 公共框架不因单个应用钩子异常拖垮路由渲染，但不静默：记录 appId 便于定位
      console.error(`[wb] 应用 ${manifest.id} onActivate 执行失败:`, error);
    }
  }
  return () => {
    try {
      if (typeof cleanup === 'function') cleanup();
    } catch (error) {
      console.error(`[wb] 应用 ${manifest.id} onActivate 清理函数执行失败:`, error);
    }
    if (!onDeactivate) return;
    try {
      onDeactivate(ctx);
    } catch (error) {
      console.error(`[wb] 应用 ${manifest.id} onDeactivate 执行失败:`, error);
    }
  };
}

/**
 * 生命周期驱动 hook：manifest 由调用方按当前路由解析（AppShell 传 findAppByPath 结果）。
 * 应用内跳转时 manifest 来自模块级注册表、引用稳定，effect 不重跑，不会重复触发激活。
 */
export function useAppLifecycle(manifest: WorkbenchAppManifest | undefined) {
  const { user, isAdmin } = useAuth();
  useEffect(() => {
    if (!manifest) return;
    // ctx 按激活时刻的用户态快照构建；登录态变化经下方依赖触发一次「离开→进入」语义刷新
    const ctx: AppRuntimeCtx = { user, isAdmin, appId: manifest.id };
    return activateApp(manifest, ctx);
    // manifest 以 id 参与依赖（对象来自注册表引用稳定），避免应用内跳转重复激活
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [manifest?.id, user?.userId, isAdmin]);
}
