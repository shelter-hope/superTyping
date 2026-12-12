/**
 * 远程应用清单注册表测试：未登录清空、条目安全校验与字段降级、桥接路由注入幂等、拉取失败降级、订阅广播。
 * 清单服务、外部注册表与全局路由表均以替身注入，验证「清单 → 注册」的协议与降级语义。
 */
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { RemoteAppCatalogEntry } from '@/services/workbench';

const mocks = vi.hoisted(() => ({
  fetchRemoteApps: vi.fn(),
  registerExternalApps: vi.fn(),
  routes: [] as { name: string; path: string; [key: string]: unknown }[],
}));

vi.mock('@/services/workbench', () => ({ fetchRemoteApps: mocks.fetchRemoteApps }));
vi.mock('./registry', () => ({ registerExternalApps: mocks.registerExternalApps }));
vi.mock('./apps.remote.local', () => ({ localRemoteApps: [] }));
vi.mock('@/routes', () => ({ default: mocks.routes }));

import { getRemoteAppsVersion, loadRemoteApps, subscribeRemoteApps } from './registry.remote';

function entryOf(patch: Partial<RemoteAppCatalogEntry> = {}): RemoteAppCatalogEntry {
  return {
    id: 'team',
    title: '团队协作',
    blurb: '远程应用',
    icon: 'box',
    order: 5,
    basePath: '/apps/team',
    homePath: '/apps/team',
    category: 'tool',
    permissions: ['profile', 'stats'],
    remote: {
      entryUrl: 'https://team.example.com/index.html',
      allowedOrigins: ['https://team.example.com'],
      sandbox: 'iframe',
    },
    ...patch,
  } as RemoteAppCatalogEntry;
}

beforeEach(() => {
  mocks.fetchRemoteApps.mockReset().mockResolvedValue([]);
  mocks.registerExternalApps.mockReset();
  mocks.routes.length = 0;
  mocks.routes.push({ name: 'home', path: '/' }, { name: 'remote:stale:index', path: '/apps/stale' });
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('workbench registry.remote', () => {
  it('未登录时清空外部清单并广播，不请求服务端', async () => {
    const before = getRemoteAppsVersion();

    await loadRemoteApps({ user: null });

    expect(mocks.fetchRemoteApps).not.toHaveBeenCalled();
    expect(mocks.registerExternalApps).toHaveBeenCalledWith([]);
    expect(getRemoteAppsVersion()).toBe(before + 1);
  });

  it('合法条目转换为 manifest，并校正 homePath/分类/权限', async () => {
    mocks.fetchRemoteApps.mockResolvedValue([
      entryOf({ homePath: '/other/home', category: 'bad-category' as never, permissions: ['profile', 'hacker', 'admin'] as never }),
    ]);

    await loadRemoteApps({ user: { userId: 1 } });

    const manifests = mocks.registerExternalApps.mock.calls[0][0] as Record<string, unknown>[];
    expect(manifests).toHaveLength(1);
    expect(manifests[0]).toMatchObject({
      id: 'team',
      homePath: '/apps/team',
      basePath: '/apps/team',
      routes: [],
      permissions: ['profile', 'admin'],
      remote: {
        entryUrl: 'https://team.example.com/index.html',
        allowedOrigins: ['https://team.example.com'],
        sandbox: 'iframe',
      },
    });
    expect(manifests[0].category).toBeUndefined();
    const enabled = manifests[0].enabled as (ctx: { user: unknown }) => boolean;
    expect(enabled({ user: null })).toBe(false);
    expect(enabled({ user: { userId: 1 } })).toBe(true);
  });

  it('注入桥接路由时移除旧远程路由，重复加载不重复追加', async () => {
    mocks.fetchRemoteApps.mockResolvedValue([entryOf()]);

    await loadRemoteApps({ user: { userId: 1 } });
    expect(mocks.routes.map((route) => route.name)).toEqual([
      'home',
      'remote:team:index',
      'remote:team:wildcard',
    ]);
    expect(mocks.routes[1]).toMatchObject({ path: '/apps/team', requireAuth: true, visible: false });
    expect(mocks.routes[2]).toMatchObject({ path: '/apps/team/*', requireAuth: true });

    await loadRemoteApps({ user: { userId: 1 } });
    expect(mocks.routes.filter((route) => route.name.startsWith('remote:')).length).toBe(2);
  });

  it('非法 id/basePath/沙箱/来源清单被丢弃', async () => {
    const warnSpy = vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    mocks.fetchRemoteApps.mockResolvedValue([
      entryOf({ id: '' }),
      entryOf({ id: 'no-slash', basePath: 'apps/no-slash' }),
      entryOf({ id: 'wild', basePath: '/apps/*' }),
      entryOf({ id: 'escape', basePath: '/apps/../x' }),
      entryOf({ id: 'bad-sandbox', remote: { ...entryOf().remote, sandbox: 'same-origin' as never } }),
      entryOf({ id: 'no-origin', remote: { ...entryOf().remote, allowedOrigins: [] } }),
    ]);

    await loadRemoteApps({ user: { userId: 1 } });

    expect(mocks.registerExternalApps.mock.calls[0][0]).toEqual([]);
    expect(mocks.routes.map((route) => route.name)).toEqual(['home']);
    expect(warnSpy).toHaveBeenCalled();
  });

  it('清单拉取失败时降级为空清单并保留静态路由', async () => {
    const warnSpy = vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    mocks.fetchRemoteApps.mockRejectedValue(new Error('network'));
    mocks.routes.push({ name: 'remote:team:index', path: '/apps/team' });

    await loadRemoteApps({ user: { userId: 1 } });

    expect(mocks.registerExternalApps).toHaveBeenCalledWith([]);
    expect(mocks.routes.map((route) => route.name)).toEqual(['home']);
    expect(warnSpy).toHaveBeenCalledWith(
      expect.stringContaining('远程应用清单拉取失败'),
      expect.any(Error)
    );
  });

  it('清单变更通知订阅者，退订后不再通知', async () => {
    const listener = vi.fn();
    const unsubscribe = subscribeRemoteApps(listener);
    mocks.fetchRemoteApps.mockResolvedValue([entryOf()]);

    await loadRemoteApps({ user: { userId: 1 } });
    expect(listener).toHaveBeenCalledTimes(1);

    unsubscribe();
    unsubscribe();
    await loadRemoteApps({ user: null });
    expect(listener).toHaveBeenCalledTimes(1);
  });
});
