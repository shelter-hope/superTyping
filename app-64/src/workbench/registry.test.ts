import { describe, expect, it } from 'vitest';
import { buildWorkbenchRoutes } from './buildRoutes';
import { enabledApps, findAppByPath, workbenchApps } from './registry';
import { APP_CATEGORIES, APP_PERMISSIONS } from './types';

/**
 * 注册表护栏测试：应用接入协议的运行时门禁。
 * 类型层约束只在编译期生效，远程应用清单（registry.remote）等运行时注册会绕过编译期，
 * 本测试固化协议不变量，未来远程清单校验复用同一组断言逻辑。
 */
describe('workbench registry 护栏', () => {
  it('应用 id 与 order 均唯一且静态表按 order 升序', () => {
    const ids = workbenchApps.map((app) => app.id);
    expect(new Set(ids).size).toBe(ids.length);

    const orders = workbenchApps.map((app) => app.order);
    expect(new Set(orders).size).toBe(orders.length);
    expect(orders).toEqual([...orders].sort((a, b) => a - b));
  });

  it('basePath 唯一且互不为前缀（防 findAppByPath 匹配二义）', () => {
    const basePaths = workbenchApps.map((app) => app.basePath);
    expect(new Set(basePaths).size).toBe(basePaths.length);

    for (const a of workbenchApps) {
      for (const b of workbenchApps) {
        if (a.id === b.id) continue;
        // 任一应用 basePath 不得是另一应用的前缀（含相等），否则路由解析归属不唯一
        expect(
          b.basePath.startsWith(`${a.basePath}/`),
          `${a.basePath} 不应为 ${b.basePath} 的前缀`
        ).toBe(false);
      }
    }
  });

  it('category 与 permissions 仅允许协议白名单枚举值', () => {
    for (const app of workbenchApps) {
      if (app.category) expect(APP_CATEGORIES).toContain(app.category);
      for (const permission of app.permissions ?? []) {
        expect(APP_PERMISSIONS).toContain(permission);
      }
    }
  });

  it('homePath 必须归属本应用 basePath 且可被 findAppByPath 正确解析', () => {
    for (const app of workbenchApps) {
      expect(
        app.homePath === app.basePath || app.homePath.startsWith(`${app.basePath}/`),
        `${app.id}.homePath 越界：${app.homePath}`
      ).toBe(true);
      expect(findAppByPath(app.homePath)?.id).toBe(app.id);
    }
  });

  it('路由段不得以 / 开头（buildRoutes 拼接安全）且应用内全路径唯一', () => {
    const seen = new Set<string>();
    for (const app of workbenchApps) {
      for (const route of app.routes) {
        expect(route.path.startsWith('/'), `${app.id} 路由 ${route.path} 以 / 开头`).toBe(false);
        const fullPath = route.path ? `${app.basePath}/${route.path}` : app.basePath;
        expect(seen.has(fullPath), `重复路由：${fullPath}`).toBe(false);
        seen.add(fullPath);
      }
    }
  });

  it('远程应用声明必须给出非空 Origin 白名单（postMessage 安全基线）', () => {
    for (const app of workbenchApps) {
      if (app.remote) {
        expect(app.remote.sandbox).toBe('iframe');
        expect(app.remote.allowedOrigins.length).toBeGreaterThan(0);
        // 协议约束：远程应用路由由桥接路由生成，manifest 手写 routes 属于接入协议违规
        expect(app.routes, `${app.id} 远程应用不得手写 routes`).toHaveLength(0);
      }
    }
  });

  it('独立子产品不出现在启动台，但保留直链解析', () => {
    const visibleIds = enabledApps({ user: null, isAdmin: false }).map((app) => app.id);
    expect(visibleIds).not.toContain('civ');
    expect(findAppByPath('/apps/civ')?.id).toBe('civ');
  });

  it('实验应用在未开启 VITE_ENABLE_EXPERIMENTS 时不进入启动台', () => {
    const visibleIds = enabledApps({ user: { userId: 1 }, isAdmin: true }).map((app) => app.id);
    expect(visibleIds).not.toContain('lab');
  });

  it('实验应用在默认构建下不注册路由与旧路径别名', () => {
    const paths = buildWorkbenchRoutes().map((route) => route.path);
    expect(paths).not.toContain('/apps/lab');
    expect(paths).not.toContain('/lab');
  });

  it('enabled 过滤后 order 仍严格递增（启动台渲染顺序稳定）', () => {
    for (const ctx of [
      { user: null, isAdmin: false },
      { user: { userId: 1 }, isAdmin: false },
      { user: { userId: 1 }, isAdmin: true },
    ]) {
      const orders = enabledApps(ctx).map((app) => app.order);
      expect(orders).toEqual([...orders].sort((a, b) => a - b));
    }
  });
});
