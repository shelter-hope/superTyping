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

/** 账号角色：user 普通用户；admin 超级管理员；其余后台角色只看到被授权的分区与权限点。 */
export type UserRole =
  | 'user'
  | 'admin'
  | 'platform_admin'
  | 'content_admin'
  | 'data_admin'
  | 'support'
  | 'content_reviewer';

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

/** 训练目标周期：WEEK 自然周（周一至周日）/ MONTH 自然月 */
export type TrainingGoalPeriod = 'WEEK' | 'MONTH';

/** 训练目标设置入参，对应后端 TrainingGoalRequestDTO */
export interface TrainingGoalInput {
  periodType: TrainingGoalPeriod;
  targetGames: number;
  /** 目标准确率（%），不传表示不设准确率目标 */
  targetAccuracy?: number | null;
}

/** 训练目标与当前进度，对应后端 TrainingGoalView */
export interface TrainingGoal {
  goalId: number;
  periodType: TrainingGoalPeriod;
  targetGames: number;
  targetAccuracy: number | null;
  startDate: string;
  endDate: string;
  status: 'ACTIVE' | 'ARCHIVED';
  daysTotal: number;
  daysElapsed: number;
  daysLeft: number;
  gamesDone: number;
  /** 周期内按场次加权的平均准确率（%），无对局时为 null */
  accuracy: number | null;
  gamesProgressPercent: number;
  gamesAchieved: boolean;
  accuracyAchieved: boolean | null;
  achieved: boolean;
}
