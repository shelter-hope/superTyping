/**
 * 词库域 DTO：自定义词库与系统词库。
 * 对应后端 CustomDictionary / SystemDictionary。
 */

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
