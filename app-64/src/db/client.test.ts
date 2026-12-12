import { beforeEach, describe, expect, it, vi } from 'vitest';

const { axiosPost, requestUse, responseUse, clientMock, axiosCreate } = vi.hoisted(() => {
  const axiosPost = vi.fn();
  const requestUse = vi.fn();
  const responseUse = vi.fn();
  const clientMock = vi.fn();
  const axiosCreate = vi.fn(() =>
    Object.assign(clientMock, {
      interceptors: {
        request: { use: requestUse },
        response: { use: responseUse },
      },
    })
  );
  return { axiosPost, requestUse, responseUse, clientMock, axiosCreate };
});

vi.mock('axios', () => ({ default: { create: axiosCreate, post: axiosPost } }));

import {
  LONG_REQUEST_TIMEOUT_MS,
  REQUEST_TIMEOUT_MS,
  backendBaseUrl,
  refreshAccessToken,
  resolveBackendAssetUrl,
} from './client';
import { subscribeSessionExpired } from './sessionEvents';

const store = new Map<string, string>();
vi.stubGlobal('localStorage', {
  getItem: (key: string) => store.get(key) ?? null,
  setItem: (key: string, value: string) => {
    store.set(key, value);
  },
  removeItem: (key: string) => {
    store.delete(key);
  },
  clear: () => store.clear(),
});

// 拦截器在模块加载时注册；直接取出真实处理函数，避免发起网络请求。
const requestFulfilled = requestUse.mock.calls[0][0] as (config: any) => any;
const requestRejected = requestUse.mock.calls[0][1] as (error: any) => Promise<never>;
const responseFulfilled = responseUse.mock.calls[0][0] as (response: any) => Promise<any>;
const responseRejected = responseUse.mock.calls[0][1] as (error: any) => Promise<never>;

beforeEach(() => {
  store.clear();
  clientMock.mockReset();
  axiosPost.mockReset();
});

function httpError(
  status: number,
  data: unknown,
  url = '/game/records',
  contentType = 'application/json',
  config: Record<string, unknown> = {}
) {
  return {
    response: { status, data, headers: { 'content-type': contentType } },
    config: { url, headers: {}, ...config },
  };
}

describe('db/client 常量与资源地址', () => {
  it('默认与长请求超时', () => {
    expect(REQUEST_TIMEOUT_MS).toBe(15000);
    expect(LONG_REQUEST_TIMEOUT_MS).toBe(60000);
  });

  it('空路径返回空串', () => {
    expect(resolveBackendAssetUrl(undefined)).toBe('');
    expect(resolveBackendAssetUrl('')).toBe('');
  });

  it('绝对、协议相对、内联资源原样返回', () => {
    expect(resolveBackendAssetUrl('https://cdn.test/a.png')).toBe('https://cdn.test/a.png');
    expect(resolveBackendAssetUrl('//cdn.test/a.png')).toBe('//cdn.test/a.png');
    expect(resolveBackendAssetUrl('data:image/png;base64,xx')).toBe('data:image/png;base64,xx');
    expect(resolveBackendAssetUrl('blob:abc')).toBe('blob:abc');
  });

  it('相对路径统一落到 /uploads/ 且不重复前缀', () => {
    expect(resolveBackendAssetUrl('a.png')).toBe(`${backendBaseUrl}/uploads/a.png`);
    expect(resolveBackendAssetUrl('/uploads/a.png')).toBe(`${backendBaseUrl}/uploads/a.png`);
    expect(resolveBackendAssetUrl('uploads/a.png')).toBe(`${backendBaseUrl}/uploads/a.png`);
    expect(resolveBackendAssetUrl('/dir/a.png')).toBe(`${backendBaseUrl}/uploads/dir/a.png`);
  });
});

describe('db/client 请求拦截器', () => {
  it('登录/注册/刷新不携带 token', () => {
    store.set('auth_token', 't-1');

    ['/auth/login', '/auth/signup', '/auth/refresh'].forEach((url) => {
      const config: any = { url, headers: {} };
      expect(requestFulfilled(config)).toBe(config);
      expect(config.headers.Authorization).toBeUndefined();
    });
  });

  it('业务请求自动带上 Bearer token', () => {
    store.set('auth_token', 't-2');
    const config: any = { url: '/game/records', headers: {} };

    requestFulfilled(config);

    expect(config.headers.Authorization).toBe('Bearer t-2');
  });

  it('无 token 时不写 Authorization', () => {
    const config: any = { url: '/game/records', headers: {} };

    requestFulfilled(config);

    expect(config.headers.Authorization).toBeUndefined();
  });

  it('请求错误原样透传', async () => {
    const error = new Error('bad config');
    await expect(requestRejected(error)).rejects.toBe(error);
  });
});

describe('db/client 响应拦截器（成功）', () => {
  it('code=200 直接返回响应', async () => {
    const response = {
      data: { code: 200, msg: 'ok', data: { id: 1 } },
      headers: { 'content-type': 'application/json' },
      config: {},
    };

    expect(await responseFulfilled(response)).toBe(response);
  });

  it('缺少 code 视为成功', async () => {
    const response = { data: { id: 1 }, headers: {}, config: {} };

    expect(await responseFulfilled(response)).toBe(response);
  });

  it('业务 code 非 200 抛 ApiError 并带 msg/data', async () => {
    const response = {
      data: { code: 4001, msg: '余额不足', data: { remain: 0 } },
      headers: { 'content-type': 'application/json' },
      config: {},
    };

    await expect(responseFulfilled(response)).rejects.toMatchObject({
      message: '余额不足',
      code: 4001,
      data: { remain: 0 },
    });
  });

  it('业务错误缺 msg 时使用默认提示', async () => {
    const response = { data: { code: 5000 }, headers: {}, config: {} };

    await expect(responseFulfilled(response)).rejects.toMatchObject({ message: '请求失败' });
  });

  it('Blob 响应为 200 JSON 错误体时解包抛错', async () => {
    const response = {
      data: new Blob([JSON.stringify({ code: 4002, msg: '导出失败', data: null })], {
        type: 'application/json',
      }),
      headers: { 'content-type': 'application/json' },
      config: { responseType: 'blob' },
    };

    await expect(responseFulfilled(response)).rejects.toMatchObject({
      message: '导出失败',
      code: 4002,
    });
  });

  it('Blob 成功响应把 data 替换为业务载荷', async () => {
    const response = {
      data: new Blob([JSON.stringify({ code: 200, data: { ok: true } })], {
        type: 'application/json',
      }),
      headers: { 'content-type': 'application/json' },
      config: { responseType: 'blob' },
    };

    const result = await responseFulfilled(response);

    expect(result.data).toEqual({ ok: true });
  });

  it('非 JSON Blob 原样返回，供下载使用', async () => {
    const blob = new Blob(['csv'], { type: 'text/csv' });
    const response = {
      data: blob,
      headers: { 'content-type': 'text/csv' },
      config: { responseType: 'blob' },
    };

    expect((await responseFulfilled(response)).data).toBe(blob);
  });
});

describe('db/client 响应拦截器（错误）', () => {
  it('HTTP 状态映射默认提示并保留后端 code', async () => {
    await expect(responseRejected(httpError(404, undefined))).rejects.toMatchObject({
      message: '资源未找到',
      code: 404,
    });
  });

  it('后端错误体优先于默认提示', async () => {
    await expect(
      responseRejected(httpError(500, { code: 5001, msg: '数据库繁忙', data: { traceId: 't' } }))
    ).rejects.toMatchObject({
      message: '数据库繁忙',
      code: 5001,
      data: { traceId: 't' },
    });
  });

  it('登录 401 使用凭据错误文案且不触发清理', async () => {
    store.set('auth_token', 't-1');
    const listener = vi.fn();
    const unsubscribe = subscribeSessionExpired(listener);

    await expect(
      responseRejected(httpError(401, undefined, '/auth/login'))
    ).rejects.toMatchObject({ message: '用户名或密码错误' });

    expect(store.get('auth_token')).toBe('t-1');
    expect(listener).not.toHaveBeenCalled();
    unsubscribe();
  });

  it('非登录 401 清理会话并广播失效', async () => {
    store.set('auth_token', 't-1');
    store.set('refresh_token', 'r-1');
    const listener = vi.fn();
    const unsubscribe = subscribeSessionExpired(listener);

    await expect(responseRejected(httpError(401, undefined))).rejects.toMatchObject({
      message: '未登录或登录已过期',
      code: 401,
    });

    expect(store.size).toBe(0);
    expect(listener).toHaveBeenCalledTimes(1);
    unsubscribe();
  });

  it('401 刷新成功后在原配置上重试', async () => {
    store.set('refresh_token', 'r-1');
    axiosPost.mockResolvedValueOnce({
      data: { code: 200, data: { accessToken: 'new-token', refreshToken: 'r-2' } },
    });
    clientMock.mockResolvedValueOnce('retried');

    const error = httpError(401, undefined, '/game/records', 'application/json', {
      headers: {},
    });

    await expect(responseRejected(error)).resolves.toBe('retried');

    expect(axiosPost).toHaveBeenCalledWith(
      `${backendBaseUrl}/api/v1/auth/refresh`,
      null,
      { params: { refreshToken: 'r-1' }, timeout: REQUEST_TIMEOUT_MS }
    );
    expect(store.get('auth_token')).toBe('new-token');
    expect(store.get('refresh_token')).toBe('r-2');
    expect((error.config as any)._retry).toBe(true);
    expect((error.config as any).headers.Authorization).toBe('Bearer new-token');
    expect(clientMock).toHaveBeenCalledWith(error.config);
  });

  it('无法刷新时清理会话并拒绝', async () => {
    store.set('auth_token', 't-1');
    const listener = vi.fn();
    const unsubscribe = subscribeSessionExpired(listener);

    await expect(responseRejected(httpError(401, undefined))).rejects.toMatchObject({
      code: 401,
    });

    expect(store.size).toBe(0);
    expect(listener).toHaveBeenCalledTimes(1);
    unsubscribe();
  });

  it('刷新请求异常时同样清理会话', async () => {
    store.set('auth_token', 't-1');
    store.set('refresh_token', 'r-1');
    axiosPost.mockRejectedValueOnce(new Error('refresh down'));

    await expect(responseRejected(httpError(401, undefined))).rejects.toMatchObject({
      code: 401,
    });

    expect(store.size).toBe(0);
  });

  it('Blob 错误体解析出后端提示', async () => {
    const body = new Blob([JSON.stringify({ code: 4101, msg: '文件已失效' })], {
      type: 'application/json',
    });

    await expect(
      responseRejected(httpError(500, body, '/export/my-data', 'application/json'))
    ).rejects.toMatchObject({ message: '文件已失效', code: 4101 });
  });

  it('Blob 错误体解析失败时回退状态文案', async () => {
    const body = new Blob(['not-json'], { type: 'application/json' });

    await expect(
      responseRejected(httpError(400, body, '/export/my-data', 'application/json'))
    ).rejects.toMatchObject({ message: '请求参数错误', code: 400 });
  });

  it('网络失败提示检查网络或后端是否启动', async () => {
    await expect(
      responseRejected({ request: {}, message: 'socket hang up' })
    ).rejects.toMatchObject({
      message: '网络连接失败，请检查网络或后端服务是否启动',
      code: 0,
    });
  });

  it('疑似 CORS 的网络错误给出跨域提示', async () => {
    await expect(
      responseRejected({ request: {}, message: 'Network Error' })
    ).rejects.toMatchObject({
      message: '跨域被拦截（CORS），请确认仅由网关处理跨域且响应头无重复',
      code: 0,
    });
  });

  it('无响应且无请求信息的错误原样拒绝', async () => {
    const error = new Error('unknown');
    await expect(responseRejected(error)).rejects.toBe(error);
  });
});

describe('db/client refreshAccessToken', () => {
  it('无 refresh token 返回 null', async () => {
    expect(await refreshAccessToken()).toBeNull();
    expect(axiosPost).not.toHaveBeenCalled();
  });

  it('刷新成功写回本地存储并返回新 token', async () => {
    store.set('refresh_token', 'r-1');
    axiosPost.mockResolvedValueOnce({
      data: { data: { accessToken: 'a-2', refreshToken: 'r-2' } },
    });

    expect(await refreshAccessToken()).toBe('a-2');
    expect(store.get('auth_token')).toBe('a-2');
    expect(store.get('refresh_token')).toBe('r-2');
  });

  it('响应缺少 accessToken 返回 null 且不覆盖存储', async () => {
    store.set('refresh_token', 'r-1');
    axiosPost.mockResolvedValueOnce({ data: { data: {} } });

    expect(await refreshAccessToken()).toBeNull();
    expect(store.get('auth_token')).toBeUndefined();
  });

  it('后端未下发新 refresh token 时保留旧值', async () => {
    store.set('refresh_token', 'r-1');
    axiosPost.mockResolvedValueOnce({ data: { data: { accessToken: 'a-2' } } });

    expect(await refreshAccessToken()).toBe('a-2');
    expect(store.get('refresh_token')).toBe('r-1');
  });
});
