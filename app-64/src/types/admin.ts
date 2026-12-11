/**
 * 管理后台域 DTO：系统参数、系统怪物配置、系统通知。
 * 对应后端 SystemParam / SystemMonsterTypeConfig / SystemMonsterCommoConfig / SystemNotification。
 */

/** 系统参数，对应后端 SystemParam 实体 */
export interface SystemParam {
  paramId: number;
  paramName: string;
  paramValue: string;
  paramType?: string;
  description?: string;
  isSystem?: boolean;
  isActive?: boolean;
  createTime?: string;
  updateTime?: string;
}

/** 系统怪物类型基础配置，对应 SystemMonsterTypeConfig */
export interface SystemMonsterTypeConfig {
  id: number;
  initSpeed: number;
  initStrLength: number;
  type: string;
  score: number;
  description?: string;
  isActive?: boolean;
  updatedAt?: string;
}

/** 系统怪物公共配置，对应 SystemMonsterCommoConfig */
export interface SystemMonsterCommoConfig {
  id: number;
  minSpeed: number;
  maxSpeed: number;
  minStrLength: number;
  maxStrLength: number;
  updatedAt?: string;
}

/**
 * 开放读 API 密钥（管理端视图，对应 auth-svc api_key 表）。
 * 明文 key 只会在创建响应中返回一次，列表接口只有前缀。
 */
export interface ApiKeyEntry {
  id: number;
  userId: number;
  name: string;
  keyPrefix: string;
  scopes: string[];
  /** 每日调用配额（Asia/Shanghai 自然日），0 表示不限额 */
  dailyQuota?: number;
  /** 1-启用 0-吊销 */
  status: number;
  lastUsedAt?: string;
  expireTime?: string;
  createTime?: string;
  /** 今日调用量（Asia/Shanghai 自然日），列表接口返回 */
  todayCalls?: number;
  /** 近 7 天调用量（含今日），列表接口返回 */
  last7dCalls?: number;
}

/** 单日调用量明细，对应 GET /admin/api-keys/{id}/usage */
export interface ApiKeyUsagePoint {
  date: string;
  calls: number;
}

/** 创建响应：plainKey 需立即保存，服务端不再保存明文。 */
export interface ApiKeyCreated extends ApiKeyEntry {
  plainKey: string;
}

/** 系统通知，对应 SystemNotification */
export interface SystemNotification {
  id: number;
  userId: number;
  notificationType: number;
  notificationTitle: string;
  notificationContent: string;
  businessId?: number;
  isRead: boolean;
  isPersistent: boolean;
  expireTime?: string;
  sendTime: string;
  readTime?: string;
  createTime?: string;
}
