/**
 * 对局配置域 DTO：游戏模式、怪物配置与字符生成配置。
 * 注意：本文件的 GameMode 与 CharacterStat 与 @/game/types 中的同名类型语义不同，禁止合并。
 */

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

/** 用户怪物配置，对应 UserMonsterConfig */
export interface UserMonsterConfig {
  id: number;
  userId: number;
  initSpeed?: number;
  initStrLength: number;
  type?: string;
  updatedAt?: string;
}
