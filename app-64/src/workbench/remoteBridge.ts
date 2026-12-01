/**
 * 远程应用 iframe 桥协议（Phase 4-A）：消息形状、Origin 校验、路由哈希透传的纯函数层。
 * 协议冻结于 docs/app-integration-guide.md，改动必须同步文档；
 * 组件层（RemoteAppHost）只做编排，所有判定逻辑收敛在此以便脱离 DOM 单测。
 */

/**
 * iframe sandbox 精确枚举：只授予脚本与表单能力。
 * 不授予 allow-same-origin（阻止 iframe 内脚本读取宿主 DOM/storage/cookie）。
 */
export const REMOTE_IFRAME_SANDBOX = 'allow-scripts allow-forms';

/** 协议版本：HELLO 携带，宿主拒收不认识的版本。 */
export const REMOTE_BRIDGE_VERSION = 1;

/** iframe → 宿主：应用就绪，请求下发上下文。 */
export type BridgeHelloMessage = { type: 'HELLO'; version: number };

/** iframe → 宿主：应用内路由变化，宿主同步浏览器地址（history.replaceState，不触发宿主路由跳转）。 */
export type BridgeRouteUpMessage = { type: 'ROUTE'; path: string };

/** iframe → 宿主：内容高度变化，宿主调整 iframe 高度（协议外延的必要补充，随文档冻结）。 */
export type BridgeResizeMessage = { type: 'RESIZE'; height: number };

/** 宿主 → iframe：会话上下文（短期受限 token，长期 JWT 不出主域）。 */
export type BridgeContextMessage = {
  type: 'CONTEXT';
  appId: string;
  accessToken: string;
  tokenType: string;
  /** 有效期（秒）。 */
  expiresIn: number;
  /** 空格分隔的授权范围。 */
  scope: string;
  user: { userId?: number };
};

/** 宿主 → iframe：浏览器侧路由变化透传（iframe 内部以 hash 路由消费）。 */
export type BridgeRouteDownMessage = { type: 'ROUTE'; path: string };

/** 宿主 → iframe：登录态失效通知，应用应清理本地会话并回到未登录视图。 */
export type BridgeLogoutMessage = { type: 'LOGOUT' };

/** iframe → 宿主方向的可信消息（经 Origin 白名单 + 形状校验后的产物）。 */
export type BridgeInboundMessage = BridgeHelloMessage | BridgeRouteUpMessage | BridgeResizeMessage;

/** 宿主 → iframe 方向的消息合集。 */
export type BridgeOutboundMessage =
  | BridgeContextMessage
  | BridgeRouteDownMessage
  | BridgeLogoutMessage;

/** 非字符串载荷统一视为协议外消息，直接丢弃。 */
function asRecord(data: unknown): Record<string, unknown> | null {
  return typeof data === 'object' && data !== null ? (data as Record<string, unknown>) : null;
}

/**
 * 解析 iframe → 宿主消息：Origin 必须命中白名单（精确匹配，不带通配符），
 * 形状不合法或类型未知一律返回 null（静默丢弃，宿主不响应协议外消息）。
 */
export function parseInboundMessage(
  data: unknown,
  eventOrigin: string,
  allowedOrigins: string[]
): BridgeInboundMessage | null {
  if (!allowedOrigins.includes(eventOrigin)) return null;
  const record = asRecord(data);
  if (!record) return null;
  switch (record.type) {
    case 'HELLO':
      // 版本协商：只接受当前冻结版本，旧版本应用需升级后接入
      return record.version === REMOTE_BRIDGE_VERSION ? { type: 'HELLO', version: REMOTE_BRIDGE_VERSION } : null;
    case 'ROUTE': {
      const path = record.path;
      // 应用内子路径必须以 / 开头，防止相对路径注入破坏浏览器 URL 同步
      return typeof path === 'string' && path.startsWith('/') ? { type: 'ROUTE', path } : null;
    }
    case 'RESIZE': {
      const height = record.height;
      // 高度限定合理区间，防御恶意大值/负值破坏宿主布局
      return typeof height === 'number' && Number.isFinite(height) && height > 0 && height <= 20000
        ? { type: 'RESIZE', height }
        : null;
    }
    default:
      return null;
  }
}

/**
 * 浏览器路径 → iframe hash 透传值：basePath 之后的部分落入 `#/sub`；
 * 命中 basePath 本身（无子路径）时返回 `#/`，保证 iframe 应用收到稳定初始路由。
 */
export function resolveRemoteHash(basePath: string, pathname: string): string {
  const suffix = pathname.startsWith(`${basePath}/`) ? pathname.slice(basePath.length) : '/';
  return `#${suffix}`;
}

/**
 * iframe 上报的应用内路径 → 浏览器地址：拼回 basePath 前缀。
 * 宿主用 replaceState 同步（不产生额外 history 记录、不触发 React Router 重渲染）。
 */
export function resolveBrowserPath(basePath: string, remotePath: string): string {
  const normalized = remotePath === '/' ? '' : remotePath;
  return `${basePath}${normalized}`;
}

/**
 * 构造宿主 → iframe 的 postMessage 目标 Origin：
 * 取入口 URL 自身的 origin（iframe 实际所处源），白名单是「可接受来源」校验集，
 * 下发目标必须精确到当前应用源，避免把 token 发到同页其他源。
 */
export function resolveEntryOrigin(entryUrl: string): string | null {
  try {
    return new URL(entryUrl).origin;
  } catch {
    return null;
  }
}
