import { beforeEach, describe, expect, it, vi } from 'vitest';

const { api } = vi.hoisted(() => ({
  api: {
    get: vi.fn(),
    post: vi.fn(),
  },
}));

vi.mock('@/db/client', () => ({ apiClient: api }));

import { exchangeAppTicket, fetchRemoteApps, issueAppTicket } from './workbench';

beforeEach(() => {
  Object.values(api).forEach((method) => method.mockReset());
  api.get.mockResolvedValue({ data: { data: undefined } });
  api.post.mockResolvedValue({ data: { data: undefined } });
});

describe('services/workbench', () => {
  it('应用清单空配置返回空数组', async () => {
    expect(await fetchRemoteApps()).toEqual([]);
    expect(api.get).toHaveBeenCalledWith('/workbench/apps');
  });

  it('应用清单透传条目', async () => {
    const apps = [{ id: 'lab', title: '实验室' }];
    api.get.mockResolvedValueOnce({ data: { data: apps } });

    expect(await fetchRemoteApps()).toEqual(apps);
  });

  it('签发一次性票据', async () => {
    api.post.mockResolvedValueOnce({ data: { data: { ticket: 't-1', expiresIn: 600 } } });

    expect(await issueAppTicket()).toEqual({ ticket: 't-1', expiresIn: 600 });
    expect(api.post).toHaveBeenCalledWith('/auth/tickets');
  });

  it('票据交换返回受限短期 token', async () => {
    const result = {
      accessToken: 'at',
      tokenType: 'Bearer',
      expiresIn: 300,
      appId: 'lab',
      scope: 'lab:read',
    };
    api.post.mockResolvedValueOnce({ data: { data: result } });

    expect(await exchangeAppTicket('t-1', 'lab')).toEqual(result);
    expect(api.post).toHaveBeenCalledWith('/auth/tickets/exchange', {
      ticket: 't-1',
      appId: 'lab',
    });
  });
});
