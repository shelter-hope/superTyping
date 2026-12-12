import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('@/db/client', () => ({
  backendBaseUrl: 'http://localhost:8080',
  refreshAccessToken: vi.fn(),
}));

vi.mock('@/services/auth', () => ({
  getWsTicket: vi.fn(),
}));

class MockWebSocket {
  static OPEN = 1;
  static instances: MockWebSocket[] = [];

  url: string;
  readyState = 0;
  sent: string[] = [];
  onopen: (() => void) | null = null;
  onmessage: ((event: { data: string }) => void) | null = null;
  onclose: (() => void) | null = null;
  onerror: (() => void) | null = null;

  constructor(url: string) {
    this.url = url;
    MockWebSocket.instances.push(this);
  }

  send = vi.fn((data: string) => {
    this.sent.push(data);
  });

  close = vi.fn(() => {
    this.readyState = 3;
    this.onclose?.();
  });

  open(): void {
    this.readyState = MockWebSocket.OPEN;
    this.onopen?.();
  }
}

import { refreshAccessToken } from '@/db/client';
import { getWsTicket } from '@/services/auth';
import { imSocket } from './imSocket';

const getWsTicketMock = vi.mocked(getWsTicket);
const refreshMock = vi.mocked(refreshAccessToken);

const tokenStore = new Map<string, string>();

async function flushMicrotasks(): Promise<void> {
  await vi.advanceTimersByTimeAsync(0);
}

beforeEach(() => {
  vi.useFakeTimers();
  vi.setSystemTime(new Date('2026-12-11T10:00:00'));
  MockWebSocket.instances = [];
  tokenStore.set('auth_token', 'token-1');
  vi.stubGlobal('WebSocket', MockWebSocket);
  vi.stubGlobal('localStorage', {
    getItem: (key: string) => tokenStore.get(key) ?? null,
    setItem: (key: string, value: string) => tokenStore.set(key, value),
    removeItem: (key: string) => tokenStore.delete(key),
  });
  getWsTicketMock.mockResolvedValue('ticket-1');
  refreshMock.mockResolvedValue('refreshed-token');
});

afterEach(() => {
  // 引用计数归零会触发 shutdown 并清理定时器
  for (let i = 0; i < 5; i += 1) imSocket.release();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  vi.clearAllMocks();
  tokenStore.clear();
});

describe('services/imSocket 握手', () => {
  it('无 token 时直接进入 closed，不建立连接', async () => {
    tokenStore.delete('auth_token');
    const statuses: string[] = [];
    imSocket.onStatus((status) => statuses.push(status));

    imSocket.acquire();
    await flushMicrotasks();

    expect(MockWebSocket.instances).toHaveLength(0);
    expect(imSocket.getStatus()).toBe('closed');
    expect(statuses).toEqual(['closed']);
  });

  it('优先使用一次性票据握手', async () => {
    imSocket.acquire();
    await flushMicrotasks();

    expect(MockWebSocket.instances).toHaveLength(1);
    expect(MockWebSocket.instances[0].url).toBe('ws://localhost:8080/ws/im?ticket=ticket-1');
  });

  it('票据失败时刷新令牌并重新取票', async () => {
    getWsTicketMock.mockRejectedValueOnce(new Error('expired')).mockResolvedValueOnce('ticket-2');

    imSocket.acquire();
    await flushMicrotasks();

    expect(refreshMock).toHaveBeenCalledTimes(1);
    expect(MockWebSocket.instances[0].url).toBe('ws://localhost:8080/ws/im?ticket=ticket-2');
  });

  it('续期失败回退原始 token 直连', async () => {
    getWsTicketMock.mockRejectedValue(new Error('no ticket'));
    refreshMock.mockRejectedValue(new Error('refresh failed'));

    imSocket.acquire();
    await flushMicrotasks();

    expect(MockWebSocket.instances[0].url).toBe('ws://localhost:8080/ws/im?token=token-1');
  });

  it('续期成功但取票仍失败时使用新 token 直连', async () => {
    getWsTicketMock.mockRejectedValue(new Error('no ticket'));

    imSocket.acquire();
    await flushMicrotasks();

    expect(MockWebSocket.instances[0].url).toBe('ws://localhost:8080/ws/im?token=refreshed-token');
  });

  it('引用计数归零释放前不会重复建立连接', async () => {
    imSocket.acquire();
    imSocket.acquire();
    await flushMicrotasks();
    imSocket.release();

    expect(MockWebSocket.instances).toHaveLength(1);
    expect(imSocket.getStatus()).toBe('connecting');
  });
});

describe('services/imSocket 收发与状态', () => {
  it('打开后发送 JSON，关闭前发送返回 false', async () => {
    imSocket.acquire();
    await flushMicrotasks();
    const ws = MockWebSocket.instances[0];

    expect(imSocket.send({ type: 'PING' })).toBe(false);

    ws.open();
    expect(imSocket.getStatus()).toBe('open');
    expect(imSocket.send({ type: 'MESSAGE', text: 'hi' })).toBe(true);
    expect(ws.sent[ws.sent.length - 1]).toBe('{"type":"MESSAGE","text":"hi"}');
  });

  it('消息解析后分发给订阅者，非法 JSON 被忽略，取消订阅生效', async () => {
    imSocket.acquire();
    await flushMicrotasks();
    const ws = MockWebSocket.instances[0];
    ws.open();

    const listener = vi.fn();
    const unsubscribe = imSocket.onEvent(listener);

    ws.onmessage?.({ data: '{"type":"READ","readerId":7}' });
    ws.onmessage?.({ data: 'not-json' });
    expect(listener).toHaveBeenCalledTimes(1);
    expect(listener).toHaveBeenCalledWith({ type: 'READ', readerId: 7 });

    unsubscribe();
    ws.onmessage?.({ data: '{"type":"PONG"}' });
    expect(listener).toHaveBeenCalledTimes(1);
  });

  it('连接关闭后状态变 closed 并按 1s 起步退避重连', async () => {
    imSocket.acquire();
    await flushMicrotasks();
    MockWebSocket.instances[0].open();

    MockWebSocket.instances[0].close();
    expect(imSocket.getStatus()).toBe('closed');

    await vi.advanceTimersByTimeAsync(999);
    expect(MockWebSocket.instances).toHaveLength(1);

    await vi.advanceTimersByTimeAsync(1);
    expect(MockWebSocket.instances).toHaveLength(2);
  });

  it('连续失败退避时间翻倍，第三次重连前刷新令牌', async () => {
    imSocket.acquire();
    await flushMicrotasks();

    MockWebSocket.instances[0].close();
    await vi.advanceTimersByTimeAsync(1000);
    MockWebSocket.instances[1].close();
    await vi.advanceTimersByTimeAsync(1999);
    expect(MockWebSocket.instances).toHaveLength(2);
    await vi.advanceTimersByTimeAsync(1);
    expect(MockWebSocket.instances).toHaveLength(3);

    refreshMock.mockClear();
    MockWebSocket.instances[2].close();
    await vi.advanceTimersByTimeAsync(4000);

    expect(refreshMock).toHaveBeenCalledTimes(1);
    expect(MockWebSocket.instances).toHaveLength(4);
  });

  it('心跳定时发送 PING，超过两个周期未收到 PONG 时主动断开', async () => {
    imSocket.acquire();
    await flushMicrotasks();
    const ws = MockWebSocket.instances[0];
    ws.open();

    await vi.advanceTimersByTimeAsync(25_000);
    expect(ws.sent.filter((item) => item.includes('"PING"'))).toHaveLength(1);

    // 模拟页面挂起导致心跳定时器长期未执行，恢复后应识别半开连接
    vi.setSystemTime(new Date(Date.now() + 75_000));
    await vi.advanceTimersByTimeAsync(25_000);
    expect(ws.close).toHaveBeenCalled();
  });

  it('收到 PONG 后重置半开判定，心跳继续发送', async () => {
    imSocket.acquire();
    await flushMicrotasks();
    const ws = MockWebSocket.instances[0];
    ws.open();

    await vi.advanceTimersByTimeAsync(25_000);
    ws.onmessage?.({ data: '{"type":"PONG"}' });
    await vi.advanceTimersByTimeAsync(75_000);

    expect(ws.close).not.toHaveBeenCalled();
    expect(ws.sent.filter((item) => item.includes('"PING"')).length).toBeGreaterThanOrEqual(2);
  });

  it('异步握手期间释放到 0 会作废连接', async () => {
    let resolveTicket: ((value: string) => void) | undefined;
    getWsTicketMock.mockImplementation(
      () => new Promise<string>((resolve) => {
        resolveTicket = resolve;
      })
    );

    imSocket.acquire();
    imSocket.release();
    resolveTicket?.('late-ticket');
    await flushMicrotasks();

    expect(MockWebSocket.instances).toHaveLength(0);
    expect(imSocket.getStatus()).toBe('idle');
  });
});
