/**
 * imSocket 域 HTTP 封装：仅通过 db/client 的 apiClient 访问后端。
 * 握手优先使用一次性票据（token 不进 URL 日志），票据获取失败回退 token 直连。
 */
import { backendBaseUrl, refreshAccessToken } from '@/db/client';
import { getWsTicket } from '@/services/social';
import type { MessageDTO } from '@/types/database';

export type ImStatus = 'idle' | 'connecting' | 'open' | 'closed';

export type ImEvent =
  | { type: 'MESSAGE'; message: MessageDTO }
  | { type: 'READ'; readerId: number }
  | { type: 'TYPING'; userId: number; typing: boolean }
  | { type: 'PRESENCE'; userId: number; online: boolean }
  | { type: 'FRIEND_REQUEST'; senderId: number; requestId: number; applyMessage?: string }
  | { type: 'RECALL'; clientMsgId: string }
  | { type: 'ACK'; clientMsgId: string; id: number; serverSeq?: number }
  | { type: 'UNREAD'; count: number }
  /** 群变更同步：仅 groupId，收到后拉取群列表与成员 */
  | { type: 'GROUP'; groupId: number; time?: string }
  | { type: 'ERROR'; message: string; clientMsgId?: string }
  | { type: 'PONG' };

type EventListener = (event: ImEvent) => void;
type StatusListener = (status: ImStatus) => void;

const HEARTBEAT_MS = 25_000;
const RECONNECT_BASE_MS = 1_000;
const RECONNECT_MAX_MS = 15_000;

function wsBase(): string {
  return (
    (import.meta.env.VITE_IM_WS_URL as string | undefined) ||
    backendBaseUrl.replace(/^http/, 'ws') + '/ws/im'
  );
}

/**
 * 全局唯一的 IM 长连接。页面通过 acquire/release 引用计数共享，
 * 最后一个使用者 release 后才真正断开。
 */
class ImSocket {
  private ws: WebSocket | null = null;
  private status: ImStatus = 'idle';
  private refCount = 0;
  private retry = 0;
  /** 连接代际：异步取票据期间发生重连/关闭时，作废陈旧连接流程。 */
  private connectGen = 0;
  private heartbeatTimer: ReturnType<typeof setInterval> | null = null;
  /** 最近一次发出 PING 的时间；收到 PONG 归零，用于识别半开连接。 */
  private pingSentAt = 0;
  private reconnectTimer: ReturnType<typeof setTimeout> | null = null;
  private readonly eventListeners = new Set<EventListener>();
  private readonly statusListeners = new Set<StatusListener>();

  acquire() {
    this.refCount += 1;
    if (this.refCount === 1) this.connect();
  }

  release() {
    this.refCount = Math.max(0, this.refCount - 1);
    if (this.refCount === 0) this.shutdown();
  }

  getStatus(): ImStatus {
    return this.status;
  }

  onEvent(listener: EventListener): () => void {
    this.eventListeners.add(listener);
    return () => this.eventListeners.delete(listener);
  }

  onStatus(listener: StatusListener): () => void {
    this.statusListeners.add(listener);
    return () => this.statusListeners.delete(listener);
  }

  /** 连接打开时发出一帧。关闭时返回 false，调用方改走 HTTP。 */
  send(payload: object): boolean {
    if (this.ws?.readyState !== WebSocket.OPEN) return false;
    this.ws.send(JSON.stringify(payload));
    return true;
  }

  private setStatus(status: ImStatus) {
    if (this.status === status) return;
    this.status = status;
    this.statusListeners.forEach((l) => l(status));
  }

  private connect() {
    // token 可能在重连期间刷新，每次连接都重新读取
    const token = localStorage.getItem('auth_token');
    if (!token) {
      this.setStatus('closed');
      return;
    }

    this.setStatus('connecting');
    const gen = ++this.connectGen;
    this.openWithTicket(gen, token);
  }

  /** 优先消费一次性票据握手；票据失败先刷新令牌重试，仍失败才回退 token 直连。 */
  private async openWithTicket(gen: number, token: string) {
    let url: string;
    try {
      const ticket = await getWsTicket();
      if (gen !== this.connectGen || this.refCount === 0) return;
      url = `${wsBase()}?ticket=${encodeURIComponent(ticket)}`;
    } catch {
      if (gen !== this.connectGen || this.refCount === 0) return;
      // 票据失败常见于访问令牌过期：先续期一次再取票，避免直接把长效 token 放进 URL
      const refreshed = await refreshAccessToken().catch(() => null);
      if (gen !== this.connectGen || this.refCount === 0) return;
      if (refreshed) {
        try {
          const ticket = await getWsTicket();
          if (gen !== this.connectGen || this.refCount === 0) return;
          this.open(`${wsBase()}?ticket=${encodeURIComponent(ticket)}`);
          return;
        } catch {
          // 取票仍失败，走最后的 token 回退
        }
      }
      url = `${wsBase()}?token=${encodeURIComponent(refreshed || token)}`;
    }
    this.open(url);
  }

  private open(url: string) {
    const ws = new WebSocket(url);
    this.ws = ws;

    ws.onopen = () => {
      if (this.ws !== ws) return;
      this.retry = 0;
      this.pingSentAt = 0;
      this.setStatus('open');
      this.startHeartbeat();
    };

    ws.onmessage = (e) => {
      if (this.ws !== ws) return;
      let event: ImEvent;
      try {
        event = JSON.parse(e.data as string);
      } catch {
        return;
      }
      // PONG 表示链路存活，清除心跳超时标记
      if (event.type === 'PONG') {
        this.pingSentAt = 0;
      }
      this.eventListeners.forEach((l) => l(event));
    };

    ws.onclose = () => {
      if (this.ws !== ws) return;
      this.ws = null;
      this.stopHeartbeat();
      this.setStatus('closed');
      this.scheduleReconnect();
    };

    ws.onerror = () => {
      // onclose 随后触发，统一在那里处理重连
    };
  }

  private scheduleReconnect() {
    if (this.refCount === 0 || this.reconnectTimer) return;
    const delay = Math.min(RECONNECT_BASE_MS * 2 ** this.retry, RECONNECT_MAX_MS);
    this.retry += 1;
    this.reconnectTimer = setTimeout(async () => {
      this.reconnectTimer = null;
      if (this.refCount === 0) return;
      // 连续失败通常意味着令牌已失效：重连前主动续期，避免无限用过期 token 重试
      if (this.retry >= 3) {
        await refreshAccessToken().catch(() => null);
        if (this.refCount === 0) return;
      }
      this.connect();
    }, delay);
  }

  private startHeartbeat() {
    this.stopHeartbeat();
    this.heartbeatTimer = setInterval(() => {
      if (this.ws?.readyState !== WebSocket.OPEN) return;
      // 上一轮 PING 超过两个心跳周期仍无 PONG：判定半开连接，主动关闭触发重连
      if (this.pingSentAt && Date.now() - this.pingSentAt > HEARTBEAT_MS * 2) {
        this.ws.close();
        return;
      }
      this.pingSentAt = Date.now();
      this.ws.send(JSON.stringify({ type: 'PING' }));
    }, HEARTBEAT_MS);
  }

  private stopHeartbeat() {
    if (this.heartbeatTimer) {
      clearInterval(this.heartbeatTimer);
      this.heartbeatTimer = null;
    }
    this.pingSentAt = 0;
  }

  private shutdown() {
    // 作废在途的异步票据握手，避免 shutdown 后又弹出新连接
    this.connectGen += 1;
    if (this.reconnectTimer) {
      clearTimeout(this.reconnectTimer);
      this.reconnectTimer = null;
    }
    this.stopHeartbeat();
    const ws = this.ws;
    this.ws = null;
    ws?.close();
    this.retry = 0;
    this.setStatus('idle');
  }
}

export const imSocket = new ImSocket();
