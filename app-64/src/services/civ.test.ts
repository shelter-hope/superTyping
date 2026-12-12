import { beforeEach, describe, expect, it, vi } from 'vitest';

const { api } = vi.hoisted(() => ({
  api: { get: vi.fn() },
}));

vi.mock('@/db/client', () => ({ apiClient: api }));

import { fetchCivTree } from './civ';

beforeEach(() => {
  api.get.mockReset();
});

describe('services/civ', () => {
  it('一次拉取完整时间轴', async () => {
    const tree = { eras: [], domains: [], nodes: [] };
    api.get.mockResolvedValueOnce({ data: { data: tree } });

    expect(await fetchCivTree()).toEqual(tree);
    expect(api.get).toHaveBeenCalledWith('/civ/tree');
  });
});
