import axios, { type InternalAxiosRequestConfig } from 'axios';
import { createSingleFlight, shouldRefresh } from './refreshSession';
import { emitSessionExpired } from './sessionEvents';

// 定义统一响应结构
export interface ResultMessage<T> {
  code: number;
  msg: string;
  data: T;
}

function trimTrailingSlash(url: string): string {
  return url.replace(/\/+$/, '');
}

/** 默认请求超时（ms）。 */
export const REQUEST_TIMEOUT_MS = 15000;
/** AI 同步对话与文件上传等长耗时请求超时（ms），避免慢响应被默认超时提前中断。 */
export const LONG_REQUEST_TIMEOUT_MS = 60000;

/** 后端服务根路径（API 网关地址）。生产环境设置 VITE_BACKEND_BASE_URL 为实际网关地址 */
export const backendBaseUrl = trimTrailingSlash(
  import.meta.env.VITE_BACKEND_BASE_URL || 'http://localhost:8080'
);

/** 将后端返回的相对路径（如 /uploads/xxx 或 文件名）转为可访问的完整 URL */
export function resolveBackendAssetUrl(path: string | undefined): string {
  if (!path) return '';
  // 绝对地址/协议相对地址/内联资源直接返回
  if (/^(https?:)?\/\//.test(path) || path.startsWith('data:') || path.startsWith('blob:')) {
    return path;
  }
  const normalized = path.replace(/^\/+/, '');
  // 后端可能返回 uploads/x 或仅文件名，统一落到 /uploads/ 下且不重复前缀（F-25）
  const relative = normalized.startsWith('uploads/') ? normalized : `uploads/${normalized}`;
  return `${backendBaseUrl}/${relative}`;
}

export const apiClient = axios.create({
  baseURL: backendBaseUrl + '/api/v1',
  timeout: REQUEST_TIMEOUT_MS,
  paramsSerializer: {
    // Spring @RequestParam List<T> expects repeated keys: ids=1&ids=2, not ids[]=1&ids[]=2.
    indexes: null,
  },
  headers: {
    'Content-Type': 'application/json',
  },
});

// 请求拦截器：自动带上 Token（登录/注册不带，避免脏 token 干扰）
apiClient.interceptors.request.use((config) => {
  const url = config.url || '';
  const isAuthPublic =
    url.includes('/auth/login') ||
    url.includes('/auth/signup') ||
    url.includes('/auth/refresh');
  if (!isAuthPublic) {
    const token = localStorage.getItem('auth_token');
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
  }
  return config;
}, (error) => {
  return Promise.reject(error);
});

export interface ApiError extends Error {
  code?: number;
  data?: any;
}

function createApiError(message: string, code?: number, data?: any): ApiError {
  const error = new Error(message) as ApiError;
  if (code !== undefined) error.code = code;
  error.data = data;
  return error;
}

/** Blob 响应只有在 Content-Type 为 JSON 时才可能是统一错误体（下载接口正常返回二进制）。 */
function isJsonBlob(data: unknown, contentType: string): data is Blob {
  return data instanceof Blob && contentType.includes('application/json');
}

// 响应拦截器：处理统一响应结构和错误
apiClient.interceptors.response.use(async (response) => {
  const contentType = String(response.headers?.['content-type'] ?? '');

  // Blob 请求：若后端/网关以 200 + JSON 错误体返回，解析并抛错，避免错误 JSON 被当附件下载（F-07）
  if (response.config.responseType === 'blob') {
    if (isJsonBlob(response.data, contentType)) {
      const payload = JSON.parse(await response.data.text()) as ResultMessage<any>;
      if (typeof payload?.code === 'number' && payload.code !== 200) {
        throw createApiError(payload.msg || '请求失败', payload.code, payload.data);
      }
      response.data = payload.data;
    }
    return response;
  }

  const res = response.data as ResultMessage<any>;
  if (typeof res?.code === 'number' && res.code !== 200) {
    throw createApiError(res.msg || '请求失败', res.code, res.data);
  }
  return response;
}, async (error) => {
  let apiError = error as ApiError;
  
  if (error.response) {
    const status = error.response.status;
    let res: ResultMessage<any> | Blob | undefined = error.response.data;
    // 非 2xx 的 Blob 响应同样是 Blob，需先解析出后端 JSON 错误信息
    const contentType = String(error.response.headers?.['content-type'] ?? '');
    if (isJsonBlob(res, contentType)) {
      try {
        res = JSON.parse(await res.text()) as ResultMessage<any>;
      } catch {
        res = undefined;
      }
    }
    const result = res as ResultMessage<any> | undefined;
    const reqUrl = String(error.config?.url || '');
    const isLoginAttempt =
      reqUrl.includes('/auth/login') || reqUrl.includes('/auth/signup');

    apiError.code = result?.code || status;
    apiError.message =
      result?.msg ||
      (isLoginAttempt && status === 401
        ? '用户名或密码错误'
        : getDefaultErrorMessage(status));
    apiError.data = result?.data;

    const config = error.config as InternalAxiosRequestConfig & { _retry?: boolean };
    if (config && shouldRefresh(status, reqUrl, Boolean(config._retry))) {
      config._retry = true;
      return refreshAccessToken()
        .then((token) => {
          if (!token) {
            clearSession();
            return Promise.reject(apiError);
          }
          config.headers.Authorization = `Bearer ${token}`;
          return apiClient(config);
        })
        .catch(() => {
          clearSession();
          return Promise.reject(apiError);
        });
    }
    if (status === 401 && !isLoginAttempt) {
      clearSession();
    }
  } else if (error.request) {
    // 常见于 CORS：Network 面板可能仍显示 200，但 JS 读不到响应体
    const hasCorsHint =
      typeof error.message === 'string' &&
      /cors|network error|access-control/i.test(error.message);
    apiError.message = hasCorsHint
      ? '跨域被拦截（CORS），请确认仅由网关处理跨域且响应头无重复'
      : '网络连接失败，请检查网络或后端服务是否启动';
    apiError.code = 0;
  }
  
  return Promise.reject(apiError);
});

/** 刷新访问令牌（单飞，失败返回 null）。供请求拦截器与 IM 重连前主动续期复用。 */
export const refreshAccessToken = createSingleFlight(async () => {
  const refreshToken = localStorage.getItem('refresh_token');
  if (!refreshToken) return null;
  const response = await axios.post(
    backendBaseUrl + '/api/v1/auth/refresh',
    null,
    { params: { refreshToken }, timeout: REQUEST_TIMEOUT_MS },
  );
  const payload = response.data as ResultMessage<{ accessToken?: string; refreshToken?: string }>;
  const accessToken = payload?.data?.accessToken;
  if (!accessToken) return null;
  localStorage.setItem('auth_token', accessToken);
  if (payload.data?.refreshToken) localStorage.setItem('refresh_token', payload.data.refreshToken);
  return accessToken;
});

function clearSession() {
  const hadToken =
    localStorage.getItem('auth_token') !== null ||
    localStorage.getItem('refresh_token') !== null;
  localStorage.removeItem('auth_token');
  localStorage.removeItem('refresh_token');
  // 有会话才广播，避免并发 401 重复触发跳转；AuthContext 收到后清空用户并跳登录
  if (hadToken) {
    emitSessionExpired();
  }
}

function getDefaultErrorMessage(status: number): string {
  const messages: Record<number, string> = {
    400: '请求参数错误',
    401: '未登录或登录已过期',
    403: '无权访问',
    404: '资源未找到',
    500: '服务器内部错误',
  };
  return messages[status] || '请求失败';
}
