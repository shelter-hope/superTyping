import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { ActivityItem, WorkbenchAppManifest, WorkbenchUserCtx } from './types';

// 用可变数组替换静态注册表：activity 聚合逻辑只依赖清单形状，不依赖真实应用实现
vi.mock('./registry', () => ({ workbenchApps: [] as WorkbenchAppManifest[] }));

import { workbenchApps } from './registry';
import { loadRecentActivity } from './activity';

const ctx: WorkbenchUserCtx = { user: { userId: 1 }, isAdmin: false };

function app(overrides: Partial<WorkbenchAppManifest> & Pick<WorkbenchAppManifest, 'id'>): WorkbenchAppManifest {
  return {
    title: overrides.id,
    blurb: '',
    icon: '',
    order: 1,
    enabled: true,
    basePath: `/apps/${overrides.id}`,
    homePath: `/apps/${overrides.id}`,
    routes: [],
    ...overrides,
  };
}

function item(appId: string, at: string, id = at): ActivityItem {
  return { id, appId, title: id, href: `/${id}`, at };
}

beforeEach(() => {
  (workbenchApps as WorkbenchAppManifest[]).length = 0;
});

describe('workbench/activity', () => {
  it('跳过未启用应用与无活动提供者的应用', async () => {
    const enabledProvider = vi.fn(async () => [item('a', '2026-12-11T10:00:00')]);
    const disabledProvider = vi.fn(async () => [item('b', '2026-12-11T11:00:00')]);
    workbenchApps.push(
      app({ id: 'a', activityProvider: enabledProvider }),
      app({ id: 'b', enabled: false, activityProvider: disabledProvider }),
      app({ id: 'c' })
    );

    const result = await loadRecentActivity(ctx);

    expect(enabledProvider).toHaveBeenCalledTimes(1);
    expect(disabledProvider).not.toHaveBeenCalled();
    expect(result).toEqual([item('a', '2026-12-11T10:00:00')]);
  });

  it('enabled 为函数时按上下文判断', async () => {
    workbenchApps.push(
      app({
        id: 'a',
        enabled: (context) => context.isAdmin,
        activityProvider: async () => [item('a', '2026-12-11T10:00:00')],
      })
    );

    expect(await loadRecentActivity(ctx)).toEqual([]);
    expect(await loadRecentActivity({ ...ctx, isAdmin: true })).toHaveLength(1);
  });

  it('单个应用失败降级为空且不影响其他应用', async () => {
    workbenchApps.push(
      app({
        id: 'broken',
        activityProvider: async () => {
          throw new Error('boom');
        },
      }),
      app({ id: 'ok', activityProvider: async () => [item('ok', '2026-12-11T10:00:00')] })
    );

    const result = await loadRecentActivity(ctx);

    expect(result.map((entry) => entry.appId)).toEqual(['ok']);
  });

  it('跨应用扁平化后按时间倒序并截断 limit', async () => {
    workbenchApps.push(
      app({
        id: 'a',
        activityProvider: async () => [
          item('a', '2026-12-11T09:00:00', 'a-1'),
          item('a', '2026-12-11T11:00:00', 'a-2'),
        ],
      }),
      app({
        id: 'b',
        activityProvider: async () => [item('b', '2026-12-11T10:00:00', 'b-1')],
      })
    );

    const result = await loadRecentActivity(ctx, 2);

    expect(result.map((entry) => entry.id)).toEqual(['a-2', 'b-1']);
  });
});
