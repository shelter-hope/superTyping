/**
 * civ 域 HTTP 封装：仅通过 db/client 的 apiClient 访问后端。
 */
import { apiClient } from '@/db/client';

export interface CivEra {
  id: string;
  name: string;
  startYear: number;
  endYear: number;
  summary: string;
  color: string;
  sortOrder: number;
}

export interface CivDomain {
  id: string;
  name: string;
  description: string;
  color: string;
  sortOrder: number;
}

export type CivMaterialKind = 'book' | 'paper' | 'course' | 'video' | 'doc';

export interface CivMaterial {
  title: string;
  kind: CivMaterialKind | string;
  note: string;
  /** 为空表示纸质书等无线上链接的资料 */
  url: string;
}

export interface CivNode {
  id: string;
  eraId: string;
  domainId: string;
  parentId: string | null;
  name: string;
  yearLabel: string;
  yearValue: number;
  summary: string;
  principle: string;
  necessity: string;
  impact: string;
  materials: CivMaterial[];
  tags: string[];
  /** 跨领域前置技术与基础学科：表达学科复合，可多对多 */
  prerequisiteIds: string[];
  sortOrder: number;
}

export interface CivTree {
  eras: CivEra[];
  domains: CivDomain[];
  nodes: CivNode[];
}

/** 公开只读接口：一次拉取完整时间轴，布局与筛选在前端完成。 */
export async function fetchCivTree(): Promise<CivTree> {
  const response = await apiClient.get('/civ/tree');
  return response.data.data as CivTree;
}
