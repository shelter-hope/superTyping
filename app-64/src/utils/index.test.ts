import { describe, expect, it } from 'vitest';
import {
  cn,
  createQueryString,
  formatDate,
  formatNum,
  getErrorMessage,
  handleApiError,
  isApiError,
  isAuthError,
} from './index';

describe('utils/cn', () => {
  it('合并条件类名并去重冲突的 Tailwind 工具类', () => {
    expect(cn('px-2 py-1', false && 'hidden', 'px-4')).toBe('py-1 px-4');
  });
});

describe('utils/错误处理', () => {
  it('isApiError 识别带 message 的对象', () => {
    expect(isApiError({ message: '失败' })).toBe(true);
    expect(isApiError(new Error('x'))).toBe(true);
    expect(isApiError(null)).toBe(false);
    expect(isApiError('失败')).toBe(false);
  });

  it('getErrorMessage 依次取接口错误、Error 消息与兜底文案', () => {
    expect(getErrorMessage({ code: 500, message: '服务异常' })).toBe('服务异常');
    expect(getErrorMessage(new Error('网络错误'))).toBe('网络错误');
    expect(getErrorMessage('unknown')).toBe('未知错误');
  });

  it('handleApiError 在空消息时回退默认文案', () => {
    expect(handleApiError({ message: '下单失败' })).toBe('下单失败');
    expect(handleApiError({ message: '' }, '请稍后重试')).toBe('请稍后重试');
    expect(handleApiError(null)).toBe('未知错误');
  });

  it('isAuthError 仅识别 401', () => {
    expect(isAuthError({ code: 401, message: '未登录' })).toBe(true);
    expect(isAuthError({ code: 403, message: '无权限' })).toBe(false);
    expect(isAuthError(new Error('401'))).toBe(false);
  });
});

describe('utils/createQueryString', () => {
  it('设置、删除并保留既有查询参数', () => {
    const params = new URLSearchParams('a=1&b=2');

    expect(createQueryString({ b: null, c: 3, d: 'x', e: undefined }, params)).toBe('a=1&c=3&d=x');
  });

  it('无变更时返回原始查询串', () => {
    expect(createQueryString({}, new URLSearchParams('page=2'))).toBe('page=2');
  });

  it('未传 searchParams 时从空串构建', () => {
    expect(createQueryString({ page: 1 }, undefined as unknown as URLSearchParams)).toBe('page=1');
  });
});

describe('utils/格式化', () => {
  it('formatNum 对空值与非法值显示占位符', () => {
    expect(formatNum(null)).toBe('-');
    expect(formatNum(undefined)).toBe('-');
    expect(formatNum('')).toBe('-');
    expect(formatNum('abc')).toBe('-');
  });

  it('formatNum 按位数四舍五入并兼容字符串数值', () => {
    expect(formatNum(1.234)).toBe('1.2');
    expect(formatNum('12.345', 2)).toBe('12.35');
    expect(formatNum(0)).toBe('0.0');
  });

  it('formatDate 默认输出中文年月日', () => {
    const text = formatDate(new Date(2026, 0, 5));

    expect(text).toContain('2026');
    expect(text).toContain('1');
    expect(text).toContain('5');
  });

  it('formatDate 支持覆盖年月日格式', () => {
    const text = formatDate(new Date(2026, 0, 5), { year: '2-digit', month: '2-digit', day: '2-digit' });

    expect(text).toContain('26');
    expect(text).toContain('01');
    expect(text).toContain('05');
  });
});
