/**
 * 远程应用清单注册表（Phase 4-A）：从 /workbench/apps 拉取服务端清单，
 * 经安全校验与协议转换后写入 registry 外部表，并把桥接路由注入全局路由表。
 * 职责边界：只做「清单 → 注册」编排；消息协议在 remoteBridge、iframe 挂载在 RemoteAppHost。
 * 降级语义：请求失败/未登录一律清空外部表回到纯静态视图（清单未达 = 空态，不阻塞主流程）。
 */
import { createElement } from 'react';
import { lazy } from 'react';
import routes from '@/routes';
import { fetchRemoteApps, type RemoteAppCatalogEntry } from '@/services/workbench';
import { registerExternalApps } from './registry';
import { localRemoteApps } from './apps.remote.local';
import { APP_CATEGORIES, APP_PERMISSIONS, type AppPermission, type WorkbenchAppManifest } from './types';

/** 订阅版本号：清单变更（含清空）自增，驱动 React 订阅者重渲染（路由表与应用宫格刷新）。 */
let version = 0;
const listeners = new Set<() => void>();

/** useSyncExternalStore 配套：版本号快照（数值稳定性保证 only-changed 触发）。 */
export function getRemoteAppsVersion(): number {
  return version;
}

/** 清单变更订阅；返回退订函数（幂等）。 */
export function subscribeRemoteApps(listener: () => void): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

function bumpVersion(): void {
  version += 1;
  for (const listener of [...listeners]) listener();
}

/** basePath 合法性：必须是以 / 开头的无通配/无逐级回溯路径（桥接路由拼接安全前提）。 */
function isSafeBasePath(basePath: string): boolean {
  return basePath.startsWith('/') && !basePath.includes('*') && !basePath.includes('..');
}

/** 服务端清单条目 → 前端 manifest：枚举非法值丢弃、homePath 越界回退 basePath（防御服务端配置漂移）。 */
function toManifest(entry: RemoteAppCatalogEntry): WorkbenchAppManifest | null {
  if (!entry.id || !isSafeBasePath(entry.basePath)) {
    console.warn(`[registry.remote] 条目被跳过：id/basePath 不合法（${entry.id ?? '无 id'}）`);
    return null;
  }
  if (entry.remote?.sandbox !== 'iframe' || !entry.remote.allowedOrigins?.length) {
    console.warn(`[registry.remote] 条目被跳过：${entry.id} 的沙箱声明不完整`);
    return null;
  }
  const homePath =
    entry.homePath === entry.basePath || entry.homePath?.startsWith(`${entry.basePath}/`)
      ? entry.homePath
      : entry.basePath;
  return {
    id: entry.id,
    title: entry.title,
    blurb: entry.blurb,
    icon: entry.icon,
    order: entry.order,
    // 远程应用依赖登录态签票，匿名视图恒隐藏；服务端另按角色过滤可见性（前端隐藏 ≠ 授权）
    enabled: (ctx) => Boolean(ctx.user),
    basePath: entry.basePath,
    homePath,
    routes: [], // 协议约束：远程应用路由由桥接路由生成，不得手写
    category: APP_CATEGORIES.find((item) => item === entry.category),
    permissions: (entry.permissions ?? []).filter((permission): permission is AppPermission =>
      (APP_PERMISSIONS as readonly string[]).includes(permission)
    ),
    remote: {
      entryUrl: entry.remote.entryUrl,
      allowedOrigins: entry.remote.allowedOrigins,
      sandbox: 'iframe',
    },
  };
}

/**
 * 加载并注册远程应用清单（登录态变化时由壳层触发）。
 * 失败与未登录一律清空外部表（空态语义），成功后注入桥接路由并广播版本。
 */
export async function loadRemoteApps(ctx: { user: { userId?: number } | null }): Promise<void> {
  if (!ctx.user?.userId) {
    registerExternalApps([]);
    bumpVersion();
    return;
  }
  let manifests: WorkbenchAppManifest[];
  try {
    const entries = await fetchRemoteApps();
    manifests = entries
      .map(toManifest)
      .filter((manifest): manifest is WorkbenchAppManifest => manifest !== null);
  } catch (error) {
    // 清单是增强能力：拉取失败静默降级为纯静态工作台，只留日志定位
    console.warn('[registry.remote] 远程应用清单拉取失败，已降级为静态清单:', error);
    manifests = [];
  }

  // dev 本地覆盖合并：同 id 覆盖服务端条目，其余追加（生产 localRemoteApps 恒为空）
  const devExtras =
    import.meta.env.DEV && localRemoteApps.length > 0
      ? localRemoteApps.filter((local) => !manifests.some((manifest) => manifest.id === local.id))
      : [];
  const merged = [...manifests, ...devExtras].map((manifest) => ({ ...manifest }));

  registerExternalApps(merged);
  injectRemoteRoutes(merged);
  bumpVersion();
}

/**
 * 桥接路由注入（静态数组填充）：routes 为模块级共享数组（AppShell 每次渲染重新 map），
 * 注入条目后由订阅者触发重渲染即生效。幂等：先移除上一批注入项再追加，避免刷新时重复。
 * 注入位置在数组尾部：React Router v6 按特异性匹配，通配段优先级低于静态段与 404 之前的别名。
 */
function injectRemoteRoutes(manifests: WorkbenchAppManifest[]): void {
  const withoutRemote = routes.filter((route) => !route.name.startsWith('remote:'));
  routes.length = 0;
  routes.push(...withoutRemote);
  for (const manifest of manifests) {
    // RemoteAppHost 以闭包携带 manifest；lazy 包装与 LegacyRedirect 同模式（按需加载桥组件）
    const element = lazy(() =>
      import('./RemoteAppHost').then((mod) => ({
        default: function BoundRemoteApp() {
          return createElement(mod.default, { manifest });
        },
      }))
    );
    // basePath 与 basePath/* 双路由：分别命中首页与子路径
    routes.push(
      {
        name: `remote:${manifest.id}:index`,
        path: manifest.basePath,
        element,
        requireAuth: true,
        visible: false,
      },
      {
        name: `remote:${manifest.id}:wildcard`,
        path: `${manifest.basePath}/*`,
        element,
        requireAuth: true,
        visible: false,
      }
    );
  }
}
