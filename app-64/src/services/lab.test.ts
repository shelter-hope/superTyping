import { beforeEach, describe, expect, it, vi } from 'vitest';

const { api } = vi.hoisted(() => ({
  api: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    patch: vi.fn(),
    delete: vi.fn(),
  },
}));

vi.mock('@/db/client', () => ({ apiClient: api }));

import {
  createLabRun,
  createSystemLabPreset,
  deleteLabPreset,
  deleteLabRun,
  deleteSystemLabPreset,
  fetchAdminLabAlgorithms,
  fetchAdminLabPresets,
  fetchAdminLabRuns,
  fetchLabAlgorithms,
  fetchLabPresets,
  fetchLabRun,
  fetchLabRuns,
  fetchMyLabPresets,
  forkLabRunPreset,
  saveLabPreset,
  updateLabAlgorithm,
} from './lab';

const PRESET = {
  id: 1,
  userId: null,
  algorithmId: 'boids',
  name: '默认',
  params: { count: 100 },
  isPublic: true,
  system: true,
};

beforeEach(() => {
  Object.values(api).forEach((method) => method.mockReset());
  api.get.mockResolvedValue({ data: { data: undefined } });
  api.post.mockResolvedValue({ data: { data: undefined } });
  api.put.mockResolvedValue({ data: { data: undefined } });
  api.delete.mockResolvedValue({ data: { data: undefined } });
});

describe('services/lab 玩家侧', () => {
  it('拉取算法目录', async () => {
    api.get.mockResolvedValueOnce({ data: { data: [{ id: 'boids' }] } });

    expect(await fetchLabAlgorithms()).toEqual([{ id: 'boids' }]);
    expect(api.get).toHaveBeenCalledWith('/lab/algorithms');
  });

  it('公共预设与我的预设按算法过滤', async () => {
    api.get.mockResolvedValueOnce({ data: { data: [PRESET] } });
    expect(await fetchLabPresets('boids')).toEqual([PRESET]);
    expect(api.get).toHaveBeenCalledWith('/lab/presets', { params: { algorithmId: 'boids' } });

    await fetchMyLabPresets('pso');
    expect(api.get).toHaveBeenLastCalledWith('/lab/presets/mine', { params: { algorithmId: 'pso' } });
  });

  it('保存预设 POST 请求体', async () => {
    const body = { algorithmId: 'boids', name: '我的', params: { count: 20 }, isPublic: false };
    api.post.mockResolvedValueOnce({ data: { data: PRESET } });

    expect(await saveLabPreset(body)).toEqual(PRESET);
    expect(api.post).toHaveBeenCalledWith('/lab/presets', body);
  });

  it('删除预设', async () => {
    await deleteLabPreset(9);

    expect(api.delete).toHaveBeenCalledWith('/lab/presets/9');
  });
});

describe('services/lab 管理端', () => {
  it('管理端算法与预设列表', async () => {
    await fetchAdminLabAlgorithms();
    expect(api.get).toHaveBeenCalledWith('/admin/lab/algorithms');

    await fetchAdminLabPresets();
    expect(api.get).toHaveBeenLastCalledWith('/admin/lab/presets');
  });

  it('更新算法走 PUT', async () => {
    const body = {
      name: 'Boids',
      description: '群集',
      enabled: true,
      sortOrder: 1,
      defaultParams: { count: 100 },
      schemaVersion: 1,
    };
    await updateLabAlgorithm('boids', body);

    expect(api.put).toHaveBeenCalledWith('/admin/lab/algorithms/boids', body);
  });

  it('创建系统预设与删除', async () => {
    const body = { algorithmId: 'boids', name: '系统', params: { count: 1 }, isPublic: true };
    api.post.mockResolvedValueOnce({ data: { data: PRESET } });

    expect(await createSystemLabPreset(body)).toEqual(PRESET);
    expect(api.post).toHaveBeenCalledWith('/admin/lab/presets', body);

    await deleteSystemLabPreset(4);
    expect(api.delete).toHaveBeenCalledWith('/admin/lab/presets/4');
  });

  it('管理端实验记录按条件查询', async () => {
    const page = { content: [], totalElements: 0, totalPages: 0, number: 0, size: 20 };
    api.get.mockResolvedValueOnce({ data: { data: page } });
    const params = { userId: 1, algorithmId: 'boids', page: 2, size: 20 };

    expect(await fetchAdminLabRuns(params)).toEqual(page);
    expect(api.get).toHaveBeenCalledWith('/admin/lab/runs', { params });
  });

  it('管理端实验记录可不带条件查询', async () => {
    await fetchAdminLabRuns();

    expect(api.get).toHaveBeenLastCalledWith('/admin/lab/runs', { params: undefined });
  });
});

describe('services/lab 实验快照', () => {
  it('创建快照', async () => {
    const body = { algorithmId: 'boids', seed: 42, params: { count: 100 } };
    api.post.mockResolvedValueOnce({ data: { data: { id: 1 } } });

    expect(await createLabRun(body)).toEqual({ id: 1 });
    expect(api.post).toHaveBeenCalledWith('/lab/runs', body);
  });

  it('我的快照分页与详情', async () => {
    const params = { algorithmId: 'boids', page: 1, size: 10 };
    await fetchLabRuns(params);
    expect(api.get).toHaveBeenCalledWith('/lab/runs', { params });

    api.get.mockResolvedValueOnce({ data: { data: { id: 3 } } });
    expect(await fetchLabRun(3)).toEqual({ id: 3 });
    expect(api.get).toHaveBeenLastCalledWith('/lab/runs/3');
  });

  it('快照可不带条件分页', async () => {
    await fetchLabRuns();

    expect(api.get).toHaveBeenLastCalledWith('/lab/runs', { params: undefined });
  });

  it('删除快照', async () => {
    await deleteLabRun(8);

    expect(api.delete).toHaveBeenCalledWith('/lab/runs/8');
  });

  it('快照另存为预设：有名称传 name，无名称传空对象', async () => {
    api.post.mockResolvedValueOnce({ data: { data: PRESET } });
    expect(await forkLabRunPreset(6, '复刻')).toEqual(PRESET);
    expect(api.post).toHaveBeenCalledWith('/lab/runs/6/fork-preset', { name: '复刻' });

    await forkLabRunPreset(6);
    expect(api.post).toHaveBeenLastCalledWith('/lab/runs/6/fork-preset', {});
  });
});
