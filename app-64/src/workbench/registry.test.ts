import { afterEach, describe, expect, it, vi } from 'vitest';
import { buildWorkbenchRoutes } from './buildRoutes';
import {
  enabledApps,
  findAppByPath,
  launcherApps,
  registerExternalApps,
  workbenchApps,
} from './registry';
import { APP_CATEGORIES, APP_PERMISSIONS, type WorkbenchAppManifest } from './types';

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

  it('实验室与文明树作为正式子产品常显于启动台', () => {
    for (const ctx of [
      { user: null, isAdmin: false },
      { user: { userId: 1 }, isAdmin: false },
      { user: { userId: 1 }, isAdmin: true },
    ]) {
      const visibleIds = enabledApps(ctx).map((app) => app.id);
      expect(visibleIds).toContain('lab');
      expect(visibleIds).toContain('civ');
    }
  });

  it('实验室与文明树路由及旧路径别名始终注册', () => {
    const paths = buildWorkbenchRoutes().map((route) => route.path);
    expect(paths).toContain('/apps/lab');
    expect(paths).toContain('/apps/lab/:algorithmId');
    expect(paths).toContain('/apps/civ');
    expect(paths).toContain('/lab');
    expect(paths).toContain('/lab/:algorithmId');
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

/**
 * 运行时注册护栏：registry.remote 的清单最终落到这里，校验失败必须整条丢弃，
 * 否则非法 id/basePath/order 会污染 findAppByPath 与启动台排序（运行时门禁不可绕过）。
 */
describe('workbench registerExternalApps 护栏', () => {
  function remoteApp(patch: Partial<WorkbenchAppManifest> = {}): WorkbenchAppManifest {
    return {
      id: 'team',
      title: '团队协作',
      blurb: '远程应用',
      icon: 'box',
      order: 50,
      enabled: true,
      basePath: '/apps/team',
      homePath: '/apps/team',
      routes: [],
      remote: {
        entryUrl: 'https://team.example.com/index.html',
        allowedOrigins: ['https://team.example.com'],
        sandbox: 'iframe',
      },
      ...patch,
    };
  }

  afterEach(() => {
    // 外部表是模块级状态，逐例清空避免用例间相互污染
    registerExternalApps([]);
    vi.restoreAllMocks();
  });

  it('合法条目并入合并视图，可被路径解析与启动台枚举', () => {
    registerExternalApps([remoteApp()]);

    expect(findAppByPath('/apps/team')?.id).toBe('team');
    expect(findAppByPath('/apps/team/detail')?.id).toBe('team');
    expect(enabledApps({ user: { userId: 1 }, isAdmin: false }).map((app) => app.id)).toContain(
      'team'
    );
  });

  it('合并视图按 order 升序并入静态表', () => {
    registerExternalApps([
      remoteApp({ id: 'team-b', order: 55, basePath: '/apps/team-b', homePath: '/apps/team-b' }),
      remoteApp({ id: 'team-a', order: 50, basePath: '/apps/team-a', homePath: '/apps/team-a' }),
    ]);

    const ids = enabledApps({ user: { userId: 1 }, isAdmin: false })
      .filter((app) => app.id.startsWith('team-'))
      .map((app) => app.id);
    expect(ids).toEqual(['team-a', 'team-b']);
  });

  it('空 Origin 白名单整条拒绝并告警', () => {
    const warnSpy = vi.spyOn(console, 'warn').mockImplementation(() => undefined);

    registerExternalApps([
      remoteApp({ remote: { ...remoteApp().remote!, allowedOrigins: [] } }),
    ]);

    expect(findAppByPath('/apps/team')).toBeUndefined();
    expect(warnSpy).toHaveBeenCalledWith(expect.stringContaining('Origin 白名单为空'));
  });

  it('未知 category 与未知 permission 整条拒绝', () => {
    const warnSpy = vi.spyOn(console, 'warn').mockImplementation(() => undefined);

    registerExternalApps([
      remoteApp({ id: 'bad-category', category: 'unknown' as never }),
      remoteApp({
        id: 'bad-permission',
        basePath: '/apps/bad-permission',
        homePath: '/apps/bad-permission',
        order: 60,
        permissions: ['profile', 'hacker'] as never,
      }),
    ]);

    expect(findAppByPath('/apps/bad-category')).toBeUndefined();
    expect(findAppByPath('/apps/bad-permission')).toBeUndefined();
    expect(warnSpy).toHaveBeenCalledWith(expect.stringContaining('未知 category'));
    expect(warnSpy).toHaveBeenCalledWith(expect.stringContaining('permissions 含未知枚举值'));
  });

  it('id/basePath/order 与静态表或本批条目冲突时拒绝（含前缀嵌套与大小写）', () => {
    const warnSpy = vi.spyOn(console, 'warn').mockImplementation(() => undefined);

    registerExternalApps([
      remoteApp({ id: 'typing' }),
      remoteApp({ id: 'nested-static', basePath: '/apps/typing/sub', homePath: '/apps/typing/sub' }),
      remoteApp({ id: 'same-order', basePath: '/apps/same-order', homePath: '/apps/same-order', order: 10 }),
      remoteApp({ id: 'team', order: 50 }),
      remoteApp({ id: 'team-nested', basePath: '/apps/TEAM/sub', homePath: '/apps/TEAM/sub', order: 60 }),
    ]);

    expect(findAppByPath('/apps/typing')?.id).toBe('typing');
    expect(findAppByPath('/apps/same-order')).toBeUndefined();
    expect(findAppByPath('/apps/TEAM/sub')).toBeUndefined();
    expect(enabledApps({ user: { userId: 1 }, isAdmin: false }).map((app) => app.id)).toContain(
      'team'
    );
    expect(findAppByPath('/apps/team')?.id).toBe('team');
    expect(warnSpy).toHaveBeenCalledWith(expect.stringContaining('冲突'));
  });

  it('整表替换语义：重复注册后旧条目不再可解析', () => {
    registerExternalApps([remoteApp()]);
    expect(findAppByPath('/apps/team')?.id).toBe('team');

    registerExternalApps([
      remoteApp({ id: 'wiki', basePath: '/apps/wiki', homePath: '/apps/wiki', order: 55 }),
    ]);

    expect(findAppByPath('/apps/team')).toBeUndefined();
    expect(findAppByPath('/apps/wiki')?.id).toBe('wiki');
  });
});

describe('launcherApps 访客态入口完整性', () => {
  it('未登录仍返回需登录/管理员的应用，避免登录前后宫格数量突变', () => {
    const ids = launcherApps().map((app) => app.id);
    expect(ids).toContain('social');
    expect(ids).toContain('ai');
    expect(ids).toContain('admin');
    // 对照：enabledApps 会按登录态裁剪，宫格数据源必须走 launcherApps 才能保持入口稳定
    expect(enabledApps({ user: null, isAdmin: false }).map((app) => app.id)).not.toContain('social');
  });
});
