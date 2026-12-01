import { describe, expect, it } from 'vitest';
import {
  REMOTE_BRIDGE_VERSION,
  REMOTE_IFRAME_SANDBOX,
  parseInboundMessage,
  resolveBrowserPath,
  resolveEntryOrigin,
  resolveRemoteHash,
} from './remoteBridge';

/** 桥协议纯函数测试：Origin 白名单、消息形状校验、路由哈希透传（协议安全基线）。 */
describe('remoteBridge 协议', () => {
  const allowedOrigins = ['http://localhost:3100', 'https://app.example.com'];

  it('sandbox 授予最小能力：不含 allow-same-origin（阻止 iframe 读宿主 DOM/storage）', () => {
    expect(REMOTE_IFRAME_SANDBOX).not.toContain('allow-same-origin');
    expect(REMOTE_IFRAME_SANDBOX).toContain('allow-scripts');
  });

  it('Origin 不在白名单的消息一律丢弃（包括形状合法的 HELLO）', () => {
    const hello = { type: 'HELLO', version: REMOTE_BRIDGE_VERSION };
    expect(parseInboundMessage(hello, 'http://evil.example.com', allowedOrigins)).toBeNull();
    expect(parseInboundMessage(hello, 'http://localhost:3100', allowedOrigins)).toEqual({
      type: 'HELLO',
      version: REMOTE_BRIDGE_VERSION,
    });
  });

  it('HELLO 版本协商：仅接受当前冻结版本', () => {
    expect(parseInboundMessage({ type: 'HELLO', version: 99 }, allowedOrigins[0], allowedOrigins)).toBeNull();
    expect(parseInboundMessage({ type: 'HELLO' }, allowedOrigins[0], allowedOrigins)).toBeNull();
  });

  it('ROUTE 上行校验：子路径必须以 / 开头，非法形状丢弃', () => {
    expect(parseInboundMessage({ type: 'ROUTE', path: '/orders' }, allowedOrigins[0], allowedOrigins)).toEqual({
      type: 'ROUTE',
      path: '/orders',
    });
    expect(parseInboundMessage({ type: 'ROUTE', path: 'orders' }, allowedOrigins[0], allowedOrigins)).toBeNull();
    expect(parseInboundMessage({ type: 'ROUTE', path: 42 }, allowedOrigins[0], allowedOrigins)).toBeNull();
  });

  it('RESIZE 校验：只接受正且有限的合理高度，防御异常值破坏布局', () => {
    expect(parseInboundMessage({ type: 'RESIZE', height: 900 }, allowedOrigins[0], allowedOrigins)).toEqual({
      type: 'RESIZE',
      height: 900,
    });
    expect(parseInboundMessage({ type: 'RESIZE', height: -1 }, allowedOrigins[0], allowedOrigins)).toBeNull();
    expect(parseInboundMessage({ type: 'RESIZE', height: 99999 }, allowedOrigins[0], allowedOrigins)).toBeNull();
    expect(parseInboundMessage({ type: 'RESIZE', height: '900' }, allowedOrigins[0], allowedOrigins)).toBeNull();
  });

  it('未知消息类型与非对象载荷一律丢弃（宿主不响应协议外消息）', () => {
    expect(parseInboundMessage({ type: 'STEAL' }, allowedOrigins[0], allowedOrigins)).toBeNull();
    expect(parseInboundMessage('hello', allowedOrigins[0], allowedOrigins)).toBeNull();
    expect(parseInboundMessage(null, allowedOrigins[0], allowedOrigins)).toBeNull();
  });

  it('浏览器路径 → iframe hash：basePath 后缀落入 #/，子路径完整透传', () => {
    expect(resolveRemoteHash('/finance', '/finance')).toBe('#/');
    expect(resolveRemoteHash('/finance', '/finance/orders/1')).toBe('#/orders/1');
  });

  it('iframe 上报路径 → 浏览器地址：拼回 basePath，根路径不产生双斜杠尾巴', () => {
    expect(resolveBrowserPath('/finance', '/')).toBe('/finance');
    expect(resolveBrowserPath('/finance', '/orders/1')).toBe('/finance/orders/1');
  });

  it('入口 URL 解析 origin：非法 URL 返回 null（下发目标兜底）', () => {
    expect(resolveEntryOrigin('http://localhost:3100/app/index.html')).toBe('http://localhost:3100');
    expect(resolveEntryOrigin('not-a-url')).toBeNull();
  });
});
