import { adminApp } from './apps/admin';
import { aiApp } from './apps/ai';
import { civApp } from './apps/civ';
import { labApp } from './apps/lab';
import { socialApp } from './apps/social';
import { typingApp } from './apps/typing';
import { APP_CATEGORIES, APP_PERMISSIONS, type WorkbenchAppManifest, type WorkbenchUserCtx } from './types';

export const workbenchApps: WorkbenchAppManifest[] = [
  typingApp,
  labApp,
  civApp,
  socialApp,
  aiApp,
  adminApp,
].sort((a, b) => a.order - b.order);

// 远程应用运行时注册表（registry.remote 加载服务端清单后写入）；
// 静态表与外部表分离，保证现有编译期注册行为与测试基线不变
let externalApps: WorkbenchAppManifest[] = [];
let mergedView: WorkbenchAppManifest[] = workbenchApps;

/** 合并视图缓存失效后重建：静态表 + 外部表按 order 升序（同序按 id 稳定排序）。 */
function rebuildMergedView(): void {
  mergedView = [...workbenchApps, ...externalApps].sort(
    (a, b) => a.order - b.order || a.id.localeCompare(b.id)
  );
}

/**
 * 路径冲突：相等或互为前缀（/apps 与 /apps/social）都会互相遮蔽，
 * 仅精确比较会漏掉嵌套路由冲突；React Router 默认大小写不敏感，比较时统一小写（全栈排查 F-24）。
 */
function hasPathConflict(a: string, b: string): boolean {
  const left = a.toLowerCase();
  const right = b.toLowerCase();
  return left === right || left.startsWith(`${right}/`) || right.startsWith(`${left}/`);
}

/**
 * 注册运行时下发的远程应用清单（Phase 4-A，registry.remote 专用统一入口）。
 * 护栏与 registry.test.ts 同源：id/basePath/order 不得与已注册应用冲突、
 * Origin 白名单非空、category/permissions 限于白名单枚举（非法值整条拒绝）。
 * 整表替换语义：以服务端最新清单为准，重复调用即刷新。
 */
export function registerExternalApps(apps: WorkbenchAppManifest[]): void {
  const accepted: WorkbenchAppManifest[] = [];
  for (const app of apps) {
    if (app.remote?.allowedOrigins.length === 0) {
      console.warn(`[registry] 远程应用 ${app.id} 被拒绝：Origin 白名单为空`);
      continue;
    }
    if (app.category && !APP_CATEGORIES.includes(app.category)) {
      console.warn(`[registry] 远程应用 ${app.id} 被拒绝：未知 category ${String(app.category)}`);
      continue;
    }
    if ((app.permissions ?? []).some((permission) => !APP_PERMISSIONS.includes(permission))) {
      console.warn(`[registry] 远程应用 ${app.id} 被拒绝：permissions 含未知枚举值`);
      continue;
    }
    // 冲突基线只含静态表与本批已接受条目：外部表是整表替换语义，旧清单自身不算冲突
    const peers = [...workbenchApps, ...accepted];
    const conflict = peers.find(
      (existing) =>
        existing.id === app.id ||
        hasPathConflict(existing.basePath, app.basePath) ||
        existing.order === app.order
    );
    if (conflict) {
      console.warn(
        `[registry] 远程应用 ${app.id} 被拒绝：与已注册应用 ${conflict.id} 冲突（id/basePath 含前缀嵌套/order）`
      );
      continue;
    }
    accepted.push(app);
  }
  externalApps = accepted;
  rebuildMergedView();
}

/**
 * 启动台/应用切换器可见应用：过滤显式隐藏项与 enabled 判定。
 * 隐藏字段仅保留给远程应用等需要直链但不上启动台的场景。
 */
export function enabledApps(ctx: WorkbenchUserCtx): WorkbenchAppManifest[] {
  return mergedView.filter(
    (app) =>
      !app.hiddenFromLauncher &&
      (typeof app.enabled === 'function' ? app.enabled(ctx) : app.enabled)
  );
}

/**
 * 启动台完整入口：只过滤隐藏项，不按登录态裁剪。
 * 访客态仍展示全部入口（由调用方标记为锁定），避免登录前后宫格数量突变、入口忽隐忽现。
 */
export function launcherApps(): WorkbenchAppManifest[] {
  return mergedView.filter((app) => !app.hiddenFromLauncher);
}

export function findAppByPath(pathname: string): WorkbenchAppManifest | undefined {
  return mergedView.find(
    (app) => pathname === app.basePath || pathname.startsWith(`${app.basePath}/`)
  );
}
