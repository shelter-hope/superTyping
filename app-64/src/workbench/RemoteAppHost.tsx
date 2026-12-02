/**
 * 远程应用宿主（Phase 4-A）：iframe 沙箱挂载 + postMessage 桥的组件编排层。
 * 安全边界：Origin 白名单精确匹配、sandbox 最小授权（见 remoteBridge）、
 * 票据宿主代换（宿主签票→换短期 token 下发，长期 JWT 不离开主域）。
 * 消息协议见 remoteBridge.ts 与 docs/app-integration-guide.md，本组件不做协议判定。
 */
import { useEffect, useRef, useState } from 'react';
import { useLocation } from 'react-router-dom';
import { useAuth } from '@/contexts/AuthContext';
import {
  exchangeAppTicket,
  issueAppTicket,
} from '@/services/workbench';
import {
  REMOTE_IFRAME_SANDBOX,
  parseInboundMessage,
  resolveBrowserPath,
  resolveEntryOrigin,
  resolveRemoteHash,
  type BridgeOutboundMessage,
} from './remoteBridge';
import type { WorkbenchAppManifest } from './types';

/** 高度自适应缺省值：握手前与未上报 RESIZE 时的兜底高度。 */
const DEFAULT_FRAME_HEIGHT = 640;

export default function RemoteAppHost({ manifest }: { manifest: WorkbenchAppManifest }) {
  const { remote, id: appId, basePath } = manifest;
  const { user } = useAuth();
  const location = useLocation();
  const frameRef = useRef<HTMLIFrameElement>(null);
  const [height, setHeight] = useState(DEFAULT_FRAME_HEIGHT);
  const [handshakeError, setHandshakeError] = useState<string | null>(null);
  // 远程清单必须声明 remote；缺失属于注册表异常，空渲染兜底（正常流程不会走到）
  if (!remote) return null;
  const targetOrigin = resolveEntryOrigin(remote.entryUrl);

  /**
   * 向 iframe 下发消息：targetOrigin 取入口 URL 自身源（非通配），
   * 源解析失败或窗口未就绪时静默跳过（应用未挂载完成无需投递）。
   */
  const postToFrame = (message: BridgeOutboundMessage) => {
    if (!targetOrigin || !frameRef.current?.contentWindow) return;
    frameRef.current.contentWindow.postMessage(message, targetOrigin);
  };

  // 握手：收到 HELLO 后签票→换短期 token→下发 CONTEXT。
  // 票据一次性，因此每次 HELLO（含应用内刷新）都走完整代换链路
  useEffect(() => {
    let cancelled = false;
    const onMessage = async (event: MessageEvent) => {
      const inbound = parseInboundMessage(event.data, event.origin, remote.allowedOrigins);
      if (!inbound || inbound.type !== 'HELLO') return;
      setHandshakeError(null);
      try {
        const { ticket } = await issueAppTicket();
        const token = await exchangeAppTicket(ticket, appId);
        if (cancelled) return;
        postToFrame({
          type: 'CONTEXT',
          appId,
          accessToken: token.accessToken,
          tokenType: token.tokenType,
          expiresIn: token.expiresIn,
          scope: token.scope,
          user: { userId: user?.userId },
        });
      } catch (error) {
        if (!cancelled) setHandshakeError('会话票据签发失败，请在工作台重新进入应用。');
        console.warn(`[RemoteAppHost] ${appId} 票据代换失败:`, error);
      }
    };
    window.addEventListener('message', onMessage);
    return () => {
      cancelled = true;
      window.removeEventListener('message', onMessage);
    };
    // user 以 userId 基准：登录态身份变化才需要重建监听（postToFrame 闭包随渲染更新）
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [appId, remote.allowedOrigins, user?.userId]);

  // 登录态失效：通知 iframe 清理会话（应用自身销毁由卸载兜底，此消息覆盖 iframe 仍存活的窗口期）
  useEffect(() => {
    if (!user) postToFrame({ type: 'LOGOUT' });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [user]);

  // 浏览器侧路由变化透传：挂载首渲染由 iframe src 的 hash 承载，此后仅在路径变化时补发
  const lastSentPath = useRef<string | null>(null);
  useEffect(() => {
    const remotePath = location.pathname.startsWith(`${basePath}/`)
      ? location.pathname.slice(basePath.length)
      : '/';
    if (lastSentPath.current === null) {
      // 首次 effect 只记录（与 src hash 一致），避免与初始路由重复投递
      lastSentPath.current = remotePath;
      return;
    }
    if (lastSentPath.current !== remotePath) {
      lastSentPath.current = remotePath;
      postToFrame({ type: 'ROUTE', path: remotePath });
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [location.pathname, basePath]);

  // iframe → 宿主：应用内路由同步（replaceState：URL 更新但不触发 React Router 重渲染）与高度自适应
  useEffect(() => {
    const onMessage = (event: MessageEvent) => {
      const inbound = parseInboundMessage(event.data, event.origin, remote.allowedOrigins);
      if (!inbound) return;
      if (inbound.type === 'ROUTE') {
        window.history.replaceState(null, '', resolveBrowserPath(basePath, inbound.path));
      } else if (inbound.type === 'RESIZE') {
        setHeight(inbound.height);
      }
    };
    window.addEventListener('message', onMessage);
    return () => window.removeEventListener('message', onMessage);
  }, [basePath, remote.allowedOrigins]);

  return (
    <section aria-label={`${manifest.title}（远程应用）`} className="w-full">
      {handshakeError && (
        <p role="alert" className="mb-3 border border-destructive/40 bg-destructive/10 px-3 py-2 text-[13px] text-destructive">
          {handshakeError}
        </p>
      )}
      <iframe
        ref={frameRef}
        title={manifest.title}
        src={`${remote.entryUrl}${resolveRemoteHash(basePath, location.pathname)}`}
        sandbox={REMOTE_IFRAME_SANDBOX}
        referrerPolicy="no-referrer"
        className="w-full border-0 bg-background"
        style={{ height }}
      />
    </section>
  );
}
