/**
 * 用户与账号域 DTO：当前用户资料、角色、应用配置与模式配置概要。
 * 字段与后端 UserDTO / UserAppConfig / UserGameModeConfig 保持一致（camelCase）。
 */

/** 当前用户 /auth/me 返回，对应后端 UserDTO */
export interface Profile {
  userId: number;
  username: string;
  nickname: string | null;
  avatar: string;
  role: UserRole;
  /** 1 正常 / 0 禁用；历史数据可能为 null，视为正常 */
  status?: number | null;
  lastLoginTime?: string | null;
  signature?: string | null;
  createTime?: string;
}

export type UserRole = 'user' | 'admin';

/** 用户应用配置，对应 UserAppConfig */
export interface UserAppConfig {
  configId: number;
  userId: number;
  isMusic?: boolean;
  isSoundEffect?: boolean;
  showGameRecords?: boolean;
  showRankings?: boolean;
  isSearchable?: boolean;
  darkMode?: boolean;
  notificationsEnabled?: boolean;
  autoSave?: boolean;
  language?: string;
  fontSize?: number;
  theme?: string;
  createTime?: string;
  updateTime?: string;
}

/** 用户游戏模式配置概要，对应 UserGameModeConfig */
export interface UserGameModeConfigSummary {
  id: number;
  userId: number;
  modeName: string;
  monsterInitNum: number;
  monsterTypePro: string;
  createTime?: string;
  updateTime?: string;
}
