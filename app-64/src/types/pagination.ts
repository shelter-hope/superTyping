/**
 * 跨服务统一分页响应契约：page 从 1 开始，pageSize 为后端请求页大小。
 * 新增列表接口优先使用 PageResult；管理端历史接口只保证 items/total，保留 AdminPageResult 兼容。
 */
export interface PageResult<T> {
  items: T[];
  total: number;
  page?: number;
  pageSize?: number;
}

/** 管理端兼容结构：历史接口只保证 items 与 total。 */
export type AdminPageResult<T> = Pick<PageResult<T>, 'items' | 'total'>;
