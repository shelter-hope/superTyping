import { describe, expect, it } from 'vitest';
import { isPasswordChangeRequired, resolveUserId } from '@/services/auth';

describe('resolveUserId', () => {
  it('优先取新接口的 userId', () => {
    expect(resolveUserId({ userId: 12, id: 34 })).toBe(12);
  });

  it('兼容旧接口的 id', () => {
    expect(resolveUserId({ id: 34 })).toBe(34);
  });

  it('两者都没有时返回 undefined', () => {
    expect(resolveUserId({ username: 'test' })).toBeUndefined();
  });

  it('非数字 id 视为缺失，避免拼出 /user/undefined', () => {
    expect(resolveUserId({ userId: '12' })).toBeUndefined();
  });
});

/** 构造仅含载荷的 base64url 令牌片段，用于验证 claim 解析。 */
function tokenWithClaims(claims: Record<string, unknown>): string {
  const payload = btoa(JSON.stringify(claims))
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '');
  return `header.${payload}.signature`;
}

describe('isPasswordChangeRequired', () => {
  it('claim 为 true 时返回 true', () => {
    expect(isPasswordChangeRequired(tokenWithClaims({ mustChangePassword: true }))).toBe(true);
  });

  it('缺少 claim 的旧令牌按无需改密处理', () => {
    expect(isPasswordChangeRequired(tokenWithClaims({ sub: '1' }))).toBe(false);
  });

  it('格式异常令牌返回 false 而不是抛错', () => {
    expect(isPasswordChangeRequired('not-a-jwt')).toBe(false);
  });
});
