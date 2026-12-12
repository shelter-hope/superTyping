import { afterEach, describe, expect, it } from 'vitest';
import type { WorkbenchSearchItem } from './search';
import { loadSearchItems, registerSearchProvider, unregisterSearchProvider } from './search';
import type { WorkbenchUserCtx } from './types';

const ctx: WorkbenchUserCtx = { user: { userId: 1 }, isAdmin: false };

function item(appId: string, id = appId): WorkbenchSearchItem {
  return { id, appId, title: id, href: `/${id}` };
}

afterEach(() => {
  unregisterSearchProvider('a');
  unregisterSearchProvider('b');
});

describe('workbench/search', () => {
  it('汇总所有注册应用的条目', async () => {
    registerSearchProvider('a', async () => [item('a')]);
    registerSearchProvider('b', async (context) => {
      expect(context).toBe(ctx);
      return [item('b')];
    });

    const result = await loadSearchItems(ctx);

    expect(result.map((entry) => entry.id)).toEqual(['a', 'b']);
  });

  it('同一 appId 重复注册覆盖旧提供者', async () => {
    registerSearchProvider('a', async () => [item('a', 'old')]);
    registerSearchProvider('a', async () => [item('a', 'new')]);

    expect((await loadSearchItems(ctx)).map((entry) => entry.id)).toEqual(['new']);
  });

  it('注销后不再返回该应用条目', async () => {
    registerSearchProvider('a', async () => [item('a')]);
    unregisterSearchProvider('a');

    expect(await loadSearchItems(ctx)).toEqual([]);
  });

  it('单应用抛错只降级该应用为空', async () => {
    registerSearchProvider('a', async () => {
      throw new Error('boom');
    });
    registerSearchProvider('b', async () => [item('b')]);

    expect((await loadSearchItems(ctx)).map((entry) => entry.id)).toEqual(['b']);
  });

  it('无注册提供者时返回空数组', async () => {
    expect(await loadSearchItems(ctx)).toEqual([]);
  });
});
