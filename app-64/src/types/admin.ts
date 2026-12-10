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
