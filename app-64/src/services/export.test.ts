import { beforeEach, describe, expect, it, vi } from 'vitest';

const { api } = vi.hoisted(() => ({
  api: { get: vi.fn() },
}));

vi.mock('@/db/client', () => ({ apiClient: api }));

import { downloadMyData } from './export';

beforeEach(() => {
  api.get.mockReset();
});

describe('services/export', () => {
  it('按格式下载个人数据并返回 Blob', async () => {
    const blob = new Blob(['{}'], { type: 'application/json' });
    api.get.mockResolvedValueOnce({ data: blob });

    expect(await downloadMyData('json')).toBe(blob);
    expect(api.get).toHaveBeenCalledWith('/export/my-data', {
      params: { format: 'json' },
      responseType: 'blob',
    });
  });

  it('支持 csv 格式', async () => {
    const blob = new Blob(['a'], { type: 'text/csv' });
    api.get.mockResolvedValueOnce({ data: blob });

    expect(await downloadMyData('csv')).toBe(blob);
    expect(api.get).toHaveBeenLastCalledWith('/export/my-data', {
      params: { format: 'csv' },
      responseType: 'blob',
    });
  });
});
