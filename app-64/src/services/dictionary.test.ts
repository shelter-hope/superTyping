import { beforeEach, describe, expect, it, vi } from 'vitest';

const { api } = vi.hoisted(() => ({
  api: {
    get: vi.fn(),
    post: vi.fn(),
    delete: vi.fn(),
  },
}));

vi.mock('@/db/client', () => ({ apiClient: api, LONG_REQUEST_TIMEOUT_MS: 60000 }));

import {
  createCustomDictionary,
  deleteDictionary,
  getSystemDictionaries,
  getUserDictionaries,
} from './dictionary';

beforeEach(() => {
  Object.values(api).forEach((method) => method.mockReset());
  api.get.mockResolvedValue({ data: { data: undefined } });
  api.post.mockResolvedValue({ data: { data: undefined } });
  api.delete.mockResolvedValue({ data: { data: undefined } });
});

describe('services/dictionary', () => {
  it('上传自定义词库使用 FormData 与长超时', async () => {
    const file = new File(['a,b'], 'words.csv');
    api.post.mockResolvedValueOnce({ data: { data: { id: 1 } } });

    expect(await createCustomDictionary('常用', file, true)).toEqual({ id: 1 });

    const [url, formData, options] = api.post.mock.calls[0];
    expect(url).toBe('/dictionaries/custom');
    expect(formData).toBeInstanceOf(FormData);
    expect(formData.get('name')).toBe('常用');
    expect(formData.get('isPublic')).toBe('true');
    expect(formData.get('file')).toBe(file);
    expect(options).toEqual({
      headers: { 'Content-Type': 'multipart/form-data' },
      timeout: 60000,
    });
  });

  it('默认不公开', async () => {
    const file = new File(['x'], 'x.txt');

    await createCustomDictionary('私有', file);

    expect(api.post.mock.calls[0][1].get('isPublic')).toBe('false');
  });

  it('我的词库空数据返回空数组', async () => {
    expect(await getUserDictionaries()).toEqual([]);
    expect(api.get).toHaveBeenCalledWith('/dictionaries/custom');
  });

  it('我的词库透传数据', async () => {
    api.get.mockResolvedValueOnce({ data: { data: [{ id: 2 }] } });

    expect(await getUserDictionaries()).toEqual([{ id: 2 }]);
  });

  it('系统词库空数据返回空数组', async () => {
    expect(await getSystemDictionaries()).toEqual([]);
    expect(api.get).toHaveBeenCalledWith('/dictionaries/system');
  });

  it('删除自定义词库', async () => {
    await deleteDictionary(8);

    expect(api.delete).toHaveBeenCalledWith('/dictionaries/custom/8');
  });
});
