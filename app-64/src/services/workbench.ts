/**
 * workbench 域 HTTP 封装：远程应用清单与票据交换（Phase 4-A 远程应用框架的唯一 HTTP 层）。
 * 鉴权前提：清单与签票接口均需登录态（apiClient 自动携带 Bearer）；
 * 关键副作用：无（纯读/签发一次性票据，票据消费在 auth-svc 侧）。
 */
import { apiClient } from '@/db/client';

/** 服务端下发清单条目（GET /workbench/apps，对齐 auth-svc RemoteAppDTO）。 */
export interface RemoteAppCatalogEntry {
  id: string;
  title: string;
  blurb: string;
  icon: string;
  order: number;
  /** 启动台分组（game/social/ai/tool/biz），服务端配置需与前端白名单一致 */
  category?: string;
  permissions?: string[];
  basePath: string;
  homePath: string;
  remote: {
    entryUrl: string;
    allowedOrigins: string[];
    sandbox: string;
  };
}

/** 一次性应用票据（POST /auth/tickets，10 分钟有效期）。 */
export interface AppTicket {
  ticket: string;
  /** 票据剩余有效期（秒）。 */
  expiresIn?: number;
}

/** 票据交换结果：aud 受限 + scope 收缩的短期 access token，无 refresh token。 */
export interface ExchangeTokenResult {
  accessToken: string;
  tokenType: string;
  /** access token 有效期（秒）。 */
  expiresIn: number;
  appId: string;
  /** 空格分隔的授权范围。 */
  scope: string;
}

/** 拉取登录用户可见的远程应用清单（空配置返回 []）。 */
export async function fetchRemoteApps(): Promise<RemoteAppCatalogEntry[]> {
  const response = await apiClient.get('/workbench/apps');
  return (response.data.data ?? []) as RemoteAppCatalogEntry[];
}

/** 签发一次性应用票据（宿主代换第一步，长期 JWT 不离开主域）。 */
export async function issueAppTicket(): Promise<AppTicket> {
  const response = await apiClient.post('/auth/tickets');
  return response.data.data as AppTicket;
}

/** 票据交换（宿主代换第二步）：凭 ticket 换受限短期 token 下发给 iframe。 */
export async function exchangeAppTicket(
  ticket: string,
  appId: string
): Promise<ExchangeTokenResult> {
  const response = await apiClient.post('/auth/tickets/exchange', { ticket, appId });
  return response.data.data as ExchangeTokenResult;
}
