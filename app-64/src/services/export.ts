import { apiClient } from '@/db/client';

export type ExportFormat = 'json' | 'csv';

/**
 * 下载当前登录用户的个人训练数据（后端以认证上下文确定用户，不接受 userId 参数）。
 * 返回 Blob 供调用方触发浏览器下载。
 */
export async function downloadMyData(format: ExportFormat): Promise<Blob> {
  const response = await apiClient.get('/export/my-data', {
    params: { format },
    responseType: 'blob',
  });
  return response.data as Blob;
}
