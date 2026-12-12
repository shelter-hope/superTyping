import { describe, expect, it } from 'vitest';
import { NOTIFICATION_TYPE_NAMES, notificationTypeName } from './notificationTypes';

describe('features/im notificationTypes', () => {
  it('已知类型返回中文名称', () => {
    expect(notificationTypeName(1)).toBe('好友申请');
    expect(notificationTypeName(5)).toBe('异常通知');
  });

  it('未知类型、null 与 undefined 回退为系统通知', () => {
    expect(notificationTypeName(99)).toBe('系统通知');
    expect(notificationTypeName(null)).toBe('系统通知');
    expect(notificationTypeName(undefined)).toBe('系统通知');
  });

  it('字典覆盖后端 1-5 全部类型', () => {
    expect(Object.keys(NOTIFICATION_TYPE_NAMES)).toEqual(['1', '2', '3', '4', '5']);
  });
});
