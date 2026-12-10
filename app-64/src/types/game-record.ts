/**
 * 对局记录域 DTO：游戏记录、上传请求、怪物明细与排行榜条目。
 * 对应后端 GameRecord / GameRecordUploadDTO / MonsterData / LeaderboardDTO。
 */

/** 游戏记录，对应后端 GameRecord 实体 */
export interface GameRecord {
  recordId: number;
  userId: number;
  gameMode: string;
  selectedChars?: string;
  roundNum: number;
  totalScore: number;
  totalChars: number;
  correctChars: number;
  avgSpeed: number;
  peakSpeed: number;
  avgAccuracy: number;
  peakAccuracy: number;
  gameDuration: number;
  sessionId?: number;
  lastRoundId?: number;
  accuracyRatio?: number;
  gameDurationMs?: number;
  dataVersion?: number;
  createTime?: string;
}

/** 单条字符统计更新，对应后端 CharacterStatsUpdateDTO；用于本局结算时上传 */
export interface CharacterStatsUpdateDTO {
  charValue: string;
  isCorrect: boolean;
  charType?: string;
}

/** 单条按键混淆增量，对应后端 KeyConfusionUpdateDTO；录入 key_confusion 表驱动下一局定向变异 */
export interface KeyConfusionUpdateDTO {
  expectedChar: string;
  typedChar: string;
  count: number;
}

/** 上传游戏记录时的请求体，对应后端 GameRecordUploadDTO；可含怪物列表与字符统计 */
export type GameRecordUpload = Omit<GameRecord, 'recordId' | 'createTime' | 'userId'> & {
  monsters?: MonsterDataUpload[];
  customDictIds?: number[];
  systemDictIds?: number[];
  /** 本局每个字符的输入结果，用于更新 character_stats，个人页「字符统计（错误最多）」展示 */
  characterStatsUpdates?: CharacterStatsUpdateDTO[];
  /** 本局的按键混淆聚合（该打 A 却打成 B 的次数），用于更新 key_confusion 并驱动下一局定向变异 */
  confusions?: KeyConfusionUpdateDTO[];
};

export interface MonsterDataUpload {
  monsterType?: string;
  targetStr?: string;
  speed?: number;
  survivalTime?: number;
  destroyCostTime?: number;
  totalCount?: number;
  inputErrorCount?: number;
  isTrueMean?: number;
  score?: number;
  difficultyLevel?: number;
  spawnWave?: number;
  isParent?: boolean;
  roundId?: number;
  inputCount?: number;
  correctCount?: number;
  errorCount?: number;
  result?: 'KILLED' | 'MISSED' | 'EVADED' | 'COLLISION' | 'TIMEOUT' | 'ABANDONED';
  generation?: number;
  planVersion?: number;
}

/** 怪物明细，对应 MonsterData */
export interface MonsterDataEntry {
  monsterId: number;
  recordId: number;
  monsterType: string;
  targetStr: string;
  speed?: number;
  survivalTime?: number;
  destroyCostTime?: number;
  totalCount?: number;
  inputErrorCount?: number;
  isTrueMean?: number;
  score?: number;
  spawnWave?: number;
  isParent?: boolean;
  difficultyLevel?: number;
}

/** 字符串父本记录，对应 StringParent */
export interface StringParentRecord {
  id: number;
  userId: number;
  strParents: string;
  createTime?: string;
  updateTime?: string;
}

/** 排行榜条目，对应后端 LeaderboardDTO */
export interface LeaderboardEntry {
  entryId?: number;
  recordId?: number;
  userId: number;
  username: string;
  nickname: string;
  avatar: string;
  gameMode: string;
  totalScore: number;
  roundNum: number;
  avgSpeed: number;
  peakSpeed: number;
  avgAccuracy: number;
  peakAccuracy: number;
  gameDuration: number;
  createTime?: string;
  rank: number;
}
