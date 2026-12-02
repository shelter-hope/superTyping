import { beforeEach, describe, expect, it, vi } from 'vitest';

// mock HTTP 层：注册表测试只关心「清单 → 注册 → 路由注入」编排，不发起真实请求
vi.mock('@/services/workbench', () => ({
  fetchRemoteApps: vi.fn(),
}));

import routes from '@/routes';
import { enabledApps, findAppByPath } from './registry';
import { loadRemoteApps } from './registry.remote';
import { fetchRemoteApps } from '@/services/workbench';

/** 远程清单注册测试：协议转换、安全过滤、失败降级空态、桥接路由注入。 */
describe('registry.remote 远程清单注册', () => {
  // 合法夹具：order 避开静态表占用（10/20/30/40/50/90）
  const validEntry = {
    id: 'demo',
    title: '演示应用',
    blurb: '远程接入演示',
    icon: 'sparkles',
    order: 70,
    category: 'tool',
    permissions: ['profile', 'unknown-perm'], // 含非法枚举，转换时应过滤
    basePath: '/demo',
    homePath: '/elsewhere', // 越出 basePath 的 homePath，转换时应回退 basePath
    remote: {
      entryUrl: 'http://localhost:3100',
      allowedOrigins: ['http://localhost:3100'],
      sandbox: 'iframe',
    },
  };

  beforeEach(() => {
    vi.mocked(fetchRemoteApps).mockReset();
    // 每个用例先回到无远程清单基线，避免模块级外部表跨用例污染
    vi.mocked(fetchRemoteApps).mockResolvedValue([]);
    return loadRemoteApps({ user: { userId: 1 } });
  });

  it('合法清单注册后可经 findAppByPath/enabledApps 解析，且排序插入正确位置', async () => {
    vi.mocked(fetchRemoteApps).mockResolvedValue([validEntry]);
    await loadRemoteApps({ user: { userId: 1 } });

    const app = findAppByPath('/demo');
    expect(app?.id).toBe('demo');
    expect(app?.homePath).toBe('/demo'); // 越界 homePath 回退 basePath
    expect(app?.permissions).toEqual(['profile']); // 非法枚举被过滤
    // order=70 介于 settings(50) 与 admin(90) 之间，启动台顺序保持升序
    const orders = enabledApps({ user: { userId: 1 }, isAdmin: false }).map((item) => item.order);
    expect(orders).toEqual([...orders].sort((a, b) => a - b));
    expect(enabledApps({ user: null, isAdmin: false }).some((item) => item.id === 'demo')).toBe(false);
  });

  it('清单未达（请求失败）降级为空态：外部表清空、无报错外抛', async () => {
    vi.mocked(fetchRemoteApps).mockRejectedValue(new Error('network down'));
    await expect(loadRemoteApps({ user: { userId: 1 } })).resolves.toBeUndefined();
    expect(findAppByPath('/demo')).toBeUndefined();
  });

  it('未登录清空外部表（远程入口不出现在匿名视图）', async () => {
    vi.mocked(fetchRemoteApps).mockResolvedValue([validEntry]);
    await loadRemoteApps({ user: { userId: 1 } });
    await loadRemoteApps({ user: null });
    expect(findAppByPath('/demo')).toBeUndefined();
  });

  it('不安全 basePath（通配/回溯）与沙箱声明不完整的条目被整条拒绝', async () => {
    vi.mocked(fetchRemoteApps).mockResolvedValue([
      { ...validEntry, id: 'bad-base', basePath: '/bad/*' },
      { ...validEntry, id: 'bad-origin', remote: { ...validEntry.remote, allowedOrigins: [] } },
      { ...validEntry, id: 'bad-sandbox', remote: { ...validEntry.remote, sandbox: 'webview' } },
    ]);
    await loadRemoteApps({ user: { userId: 1 } });
    expect(findAppByPath('/bad')).toBeUndefined();
    expect(findAppByPath('/demo')).toBeUndefined();
  });

  it('order/basePath 与静态应用冲突的条目被拒绝，其余照常注册', async () => {
    vi.mocked(fetchRemoteApps).mockResolvedValue([
      { ...validEntry, id: 'order-clash', basePath: '/order-clash', order: 30 }, // 与 social 冲突
      validEntry,
    ]);
    await loadRemoteApps({ user: { userId: 1 } });
    expect(findAppByPath('/order-clash')).toBeUndefined();
    expect(findAppByPath('/demo')?.id).toBe('demo');
  });

  it('basePath 与既有应用前缀嵌套时被拒绝（F-24）', async () => {
    vi.mocked(fetchRemoteApps).mockResolvedValue([
      { ...validEntry, id: 'nested-clash', basePath: '/apps/social/nested', homePath: '/apps/social/nested', order: 75 },
    ]);
    await loadRemoteApps({ user: { userId: 1 } });
    expect(enabledApps({ user: { userId: 1 }, isAdmin: false }).some((item) => item.id === 'nested-clash')).toBe(false);
  });

  it('basePath 大小写变体同样视为冲突（F-24）', async () => {
    vi.mocked(fetchRemoteApps).mockResolvedValue([
      { ...validEntry, id: 'case-clash', basePath: '/APPS/SOCIAL', homePath: '/APPS/SOCIAL', order: 75 },
    ]);
    await loadRemoteApps({ user: { userId: 1 } });
    expect(enabledApps({ user: { userId: 1 }, isAdmin: false }).some((item) => item.id === 'case-clash')).toBe(false);
  });

  it('注册后注入桥接路由（basePath 精确 + 通配），刷新清单不重复注入', async () => {
    vi.mocked(fetchRemoteApps).mockResolvedValue([validEntry]);
    await loadRemoteApps({ user: { userId: 1 } });
    const names = routes.map((route) => route.name).filter((name) => name.startsWith('remote:'));
    expect(names).toEqual(['remote:demo:index', 'remote:demo:wildcard']);
    expect(routes.find((route) => route.path === '/demo')?.requireAuth).toBe(true);

    // 二次加载（清单刷新）替换而非追加
    vi.mocked(fetchRemoteApps).mockResolvedValue([]);
    await loadRemoteApps({ user: { userId: 1 } });
    expect(routes.some((route) => route.name.startsWith('remote:'))).toBe(false);
  });
});
