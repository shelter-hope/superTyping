/**
 * 统计域 DTO：字符统计、单局统计、难度参数与用户历史快照/模型参数。
 * 对应后端 CharacterStats / user_daily_stats / user_info_snapshot / user_model_params。
 */

/** 字符统计，对应后端 CharacterStats 实体 */
export interface CharacterStat {
  statId: number;
  userId: number;
  charValue: string;
  charType: string;
  totalAttempts: number;
  correctAttempts: number;
  errorCount: number;
  averageAccuracy: number | null;
  recentAccuracy: number | null;
  updateTime?: string;
}

export interface RoundStats {
  roundNumber: number;
  score: number;
  accuracy: number;
  speed: number;
  monsterCount: number;
  monstersDestroyed: number;
  avgStringLength: number;
  difficultyCoefficient: number;
  charErrors: Record<string, number>;
}

export interface DifficultyParams {
  difficultyCoefficient: number;
  baseSpeed: number;
  monsterCount: number;
  avgStringLength: number;
  monsterTypeRatios: {
    normal: number;
    attacker: number;
    evasive: number;
    smart: number;
  };
  errorCharBoost: number;
}

/** 用户每日统计，对应 UserDailyStats */
export interface UserDailyStatsEntry {
  id: number;
  userId: number;
  statDate: string;
  gameCount: number;
  totalScore: number;
  avgSpeed?: number;
  avgAccuracy?: number;
  peakSpeed?: number;
  peakAccuracy?: number;
  totalChars: number;
  correctChars: number;
  gameMode?: string;
  createTime?: string;
  updateTime?: string;
}

/** 用户历史快照，对应 UserInfoSnapshot */
export interface UserInfoSnapshotEntry {
  id: number;
  userId: number;
  snapshotTime: string;
  bestScore: number;
  bestRound: number;
  bestSpeed?: number;
  bestAccuracy?: number;
  avgSpeed?: number;
  avgAccuracy?: number;
  gameNum: number;
}

/** 用户个性化模型参数概要，对应 UserModelParams */
export interface UserModelParamsEntry {
  paramId: number;
  userId: number;
  gameMode: string;
  latestRound: number;
  lastDifficulty?: number;
  weightRealAccuracy?: number;
  weightRealSpeed?: number;
  weightCharErrorRate?: number;
  weightHistoryAccuracy?: number;
  weightHistoryPeakSpeed?: number;
  weightErrorCharRatio?: number;
  weightCurrentRound?: number;
  fatigueBufferFlag?: boolean;
  progressSpeedFlag?: boolean;
  rollbackFlag?: boolean;
  maxAdjustRatio?: number;
  smoothAdjustCoeff?: number;
  crossoverRate?: number;
  mutationRate?: number;
  speedAdjustCoeff?: number;
  lengthAdjustCoeff?: number;
  consecutiveMismatchRound?: number;
  lastAdjustTime?: string;
  createTime?: string;
  updateTime?: string;
}
