import { clsx, type ClassValue } from "clsx"
import { twMerge } from "tailwind-merge"

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs));
}

export interface ApiError {
  code?: number;
  message: string;
  data?: any;
}

export function isApiError(error: unknown): error is ApiError {
  return typeof error === 'object' && error !== null && 'message' in error;
}

export function getErrorMessage(error: unknown): string {
  if (isApiError(error)) {
    return error.message;
  }
  if (error instanceof Error) {
    return error.message;
  }
  return '未知错误';
}

export function handleApiError(error: unknown, defaultMessage?: string): string {
  const message = getErrorMessage(error);
  return message || defaultMessage || '操作失败';
}

export function isAuthError(error: unknown): boolean {
  if (isApiError(error)) {
    return error.code === 401;
  }
  return false;
}

/** 查询参数集合：键为业务查询字段名（非 URLSearchParams 方法名）。 */
export type Params = Partial<Record<string, string | number | null | undefined>>;

export function createQueryString(
  params: Params,
  searchParams: URLSearchParams
) {
  const newSearchParams = new URLSearchParams(searchParams?.toString());

  for (const [key, value] of Object.entries(params)) {
    if (value === null || value === undefined) {
      newSearchParams.delete(key);
    } else {
      newSearchParams.set(key, String(value));
    }
  }

  return newSearchParams.toString();
}

/** 后端数值可能为 null/字符串（BigDecimal），统一安全格式化，无效值显示 '-' */
export function formatNum(value: unknown, digits = 1): string {
  if (value === null || value === undefined || value === '') return '-';
  const n = Number(value);
  return Number.isFinite(n) ? n.toFixed(digits) : '-';
}

export function formatDate(
  date: Date | string | number,
  opts: Intl.DateTimeFormatOptions = {}
) {
  return new Intl.DateTimeFormat("zh-CN", {
    month: opts.month ?? "long",
    day: opts.day ?? "numeric",
    year: opts.year ?? "numeric",
    ...opts,
  }).format(new Date(date));
}