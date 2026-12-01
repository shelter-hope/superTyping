/**
 * 前端与后端 DTO 对齐的类型定义（与 Java 后端 REST 返回结构一致，camelCase）
 */

// ==================== 用户与认证 ====================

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

// ==================== 游戏记录 ====================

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

// ==================== 字符统计 ====================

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

// ==================== 词库 ====================

/** 自定义词库，对应后端 CustomDictionary 实体；words 为前端扩展（推荐词库或从文件解析） */
export interface CustomDictionary {
  dictId: number;
  userId: number;
  name: string;
  description?: string;
  wordCount: number;
  isPublic?: boolean;
  fileUrl?: string;
  fileName?: string;
  createTime?: string;
  updateTime?: string;
  /** 词条列表（后端列表接口不返回，由推荐接口或前端解析文件得到） */
  words?: string[];
}

/** 系统词库，对应后端 SystemDictionary 实体 */
export interface SystemDictionary {
  dictId: number;
  name: string;
  description?: string;
  wordCount: number;
  category?: string;
  isActive?: boolean;
  fileUrl?: string;
  fileName?: string;
  createTime?: string;
  updateTime?: string;
}

// ==================== 排行榜 ====================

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

// ==================== 游戏配置 ====================

export type GameMode = 'endless' | 'dictionary' | 'limit';

/** 怪物类型配置，对应后端 SystemMonsterConfig */
export interface MonsterConfig {
  id?: number;
  type: string;
  initSpeed?: number;
  initStrLength?: number;
  score: number;
  description?: string;
  updatedAt?: string;
}

// ==================== 好友与消息 ====================

/** 好友信息，对应后端 FriendResponseDTO */
export interface FriendResponseDTO {
  id: number;
  userId: number;
  username: string;
  avatar?: string;
  bio?: string;
  isOnline?: boolean;
  lastActiveTime?: string;
}

/** 好友请求，对应后端 FriendRequestDTO */
export interface FriendRequestDTO {
  id: number;
  senderId: number;
  senderName: string;
  receiverId: number;
  receiverName: string;
  sendTime: string;
  status: string;
  applyMessage?: string;
}

/** 消息，对应后端 MessageDTO */
export interface MessageDTO {
  id: number;
  senderId: number;
  senderName: string;
  senderAvatar?: string;
  receiverId: number;
  receiverName?: string;
  content: string;
  sendTime: string;
  isRead: boolean;
  type: string;
  conversationId?: number;
  unreadCount?: number;
  clientMsgId?: string;
  serverSeq?: number;
  recalled?: boolean;
  attachmentName?: string;
  attachmentMediaType?: string;
  attachmentSize?: number;
  /** 会话类型 1-单聊 2-群聊；群聊行 receiverId 为 0 哨兵 */
  conversationType?: 1 | 2;
  /** 群聊消息所属群ID，单聊为空 */
  groupId?: number | null;
  /** 群名称（会话列表行返回，消息行可能为空） */
  groupName?: string | null;
  /** 引用回复目标消息ID */
  quoteMessageId?: number | null;
  /** 引用内容快照（引用时刻文本，不随后续撤回联动） */
  quotePreview?: string | null;
  /** 被 @ 名单：逗号分隔用户ID字符串，含 "all" 表示 @全体；后端原样返回 */
  mentionUserIds?: string | null;
  /** 会话行字段：是否有 @我 未读 */
  hasMention?: boolean;
  /** 会话行字段：免打扰 */
  isMute?: boolean;
}

/** 群信息，对应后端 GroupDTO（JSON 字段为 id） */
export interface GroupDTO {
  id: number;
  name: string;
  ownerId: number;
  announcement?: string | null;
  memberCount: number;
  createTime?: string;
}

/** 群成员，对应后端 GroupMemberDTO */
export interface GroupMemberDTO {
  userId: number;
  username?: string;
  nickname?: string | null;
  avatar?: string;
  /** 1-群主 2-成员 */
  role: number;
  /** 是否被群主禁言 */
  muted: boolean;
  joinTime?: string;
}

/** 用户自定义表情包，对应后端 StickerDTO；图片经 /messages/attachments/{attachmentId} 获取 */
export interface StickerDTO {
  id: number;
  attachmentId: number;
  sortOrder: number;
}

// ==================== 后台管理 / 系统配置 ====================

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

export type CharSourceType = 'fixed_set' | 'dynamic' | 'dictionary' | 'mixed';
export type FrequencyMode = 'random' | 'weighted' | 'sequential' | 'adaptive';

export interface CharacterGenerationConfig {
  id?: number;
  name: string;
  description?: string;
  source_type: CharSourceType;
  fixed_characters?: string;
  min_length: number;
  max_length: number;
  char_types: string[];
  frequency_mode: FrequencyMode;
  randomness_level?: number;
  is_active?: boolean;
  is_default?: boolean;
  createTime?: string;
  updateTime?: string;
}

export type Friend = FriendResponseDTO;

/** 用户怪物配置，对应 UserMonsterConfig */
export interface UserMonsterConfig {
  id: number;
  userId: number;
  initSpeed?: number;
  initStrLength: number;
  type?: string;
  updatedAt?: string;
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

/** AI 会话概要，对应 AiConversation */
export interface AiConversationSummary {
  id: number;
  userId: number;
  aiRobotId: number;
  conversationTitle?: string;
  lastMessageId?: number;
  lastMessageTime?: string;
  isTop?: boolean;
  isMute?: boolean;
  createTime?: string;
  updateTime?: string;
}

/** AI 聊天消息，对应 AiChatMessage */
export interface AiChatMessageEntry {
  id: number;
  conversationId: number;
  userId: number;
  aiRobotId: number;
  messageRole: number;
  messageType: number;
  messageContent: string;
  sendTime: string;
  isSuccess?: boolean;
  errorMsg?: string;
  createTime?: string;
}

/** 好友关系概要，对应 FriendRelation */
export interface FriendRelationEntry {
  id: number;
  userId: number;
  friendUserId: number;
  relationStatus: number;
  applyTime: string;
  agreeTime?: string;
  createTime?: string;
  updateTime?: string;
}

/** 好友聊天消息概要，对应 FriendChatMessage */
export interface FriendChatMessageEntry {
  id: number;
  conversationId: number;
  senderId: number;
  receiverId: number;
  messageType: number;
  messageContent: string;
  sendTime: string;
  readStatus: number;
  readTime?: string;
  isRecall: boolean;
  recallTime?: string;
  createTime?: string;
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
