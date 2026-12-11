import type { ComponentType, LazyExoticComponent } from 'react';

export type WorkbenchUserCtx = {
  user: { userId?: number } | null;
  isAdmin: boolean;
};

// 启动台分组与权限数据域枚举：集中一处维护，静态注册表（编译期约束）与
// 未来远程应用清单（registry.remote 运行时校验）共用同一白名单
export const APP_CATEGORIES = ['game', 'social', 'ai', 'lab', 'civ', 'tool', 'biz'] as const;
export type AppCategory = (typeof APP_CATEGORIES)[number];

export const APP_PERMISSIONS = ['profile', 'friends', 'stats', 'admin'] as const;
export type AppPermission = (typeof APP_PERMISSIONS)[number];

export type WorkbenchRoute = {
  path: string;
  name: string;
  element: LazyExoticComponent<ComponentType>;
  requireAuth?: boolean;
  requireAdmin?: boolean;
  nav?: boolean;
  immersive?: boolean;
  /** 是否出现在旧顶栏式应用内导航（typing 等） */
  appNav?: boolean;
};

export type ActivityItem = {
  id: string;
  appId: string;
  title: string;
  subtitle?: string;
  href: string;
  at: string;
};

/** 应用运行时上下文：生命周期钩子与应用间事件的统一入参（用户态 + 归属应用） */
export type AppRuntimeCtx = WorkbenchUserCtx & { appId: string };

/** 应用生命周期：进入/离开 basePath 时由 useAppLifecycle 驱动；onActivate 返回的清理函数在 onDeactivate 前调用 */
export type AppLifecycle = {
  onActivate?: (ctx: AppRuntimeCtx) => void | (() => void);
  onDeactivate?: (ctx: AppRuntimeCtx) => void;
};

/** 远程应用（iframe 沙箱）：声明后由桥接路由（RemoteAppHost）生成 routes，manifest.routes 不再手写 */
export type RemoteAppEntry = {
  /** 应用入口 URL（独立部署） */
  entryUrl: string;
  /** postMessage 白名单 Origin，空名单视为配置错误 */
  allowedOrigins: string[];
  sandbox: 'iframe';
};

export type WorkbenchAppManifest = {
  id: string;
  title: string;
  blurb: string;
  icon: string;
  order: number;
  enabled: boolean | ((ctx: WorkbenchUserCtx) => boolean);
  basePath: string;
  homePath: string;
  routes: WorkbenchRoute[];
  activityProvider?: (ctx: WorkbenchUserCtx) => Promise<ActivityItem[]>;
  /** 启动台分组（缺省归入「未分类」组） */
  category?: AppCategory;
  /** 声明所需数据域；敏感应用入口还受服务端下发清单共同控制（前端隐藏 ≠ 授权） */
  permissions?: AppPermission[];
  /** 独立子产品：不进入启动台/应用切换器，但保留 basePath 直链与独立部署 */
  hiddenFromLauncher?: boolean;
  /**
   * 实验能力标记：默认生产构建不注册路由、不进入启动台。
   * 需显式设置 VITE_ENABLE_EXPERIMENTS=true 才启用，避免实验功能混入主线交付。
   */
  experimental?: boolean;
  lifecycle?: AppLifecycle;
  remote?: RemoteAppEntry;
};
