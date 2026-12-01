/**
 * 工作台全局搜索注册表：应用可向 Shell 的命令面板（Ctrl+K）注册自己的可搜条目。
 * 设计边界：只做「条目供给」注册，不做全局可变共享状态；跨应用数据仍以 services 重新拉取为准。
 */
import type { WorkbenchUserCtx } from './types';

/** 全局搜索条目：跨应用统一形态，keywords 供输入匹配（含拼音/别名场景） */
export type WorkbenchSearchItem = {
  id: string;
  appId: string;
  title: string;
  subtitle?: string;
  href: string;
  keywords?: string;
};

type SearchProvider = (ctx: WorkbenchUserCtx) => Promise<WorkbenchSearchItem[]>;

/** 按 appId 注册（同 appId 重复注册覆盖，便于应用热更新）；provider 内部自行处理失败降级为空 */
const providers = new Map<string, SearchProvider>();

export function registerSearchProvider(appId: string, provider: SearchProvider): void {
  providers.set(appId, provider);
}

export function unregisterSearchProvider(appId: string): void {
  providers.delete(appId);
}

/** 并行收集全部注册条目；单应用失败只降级该应用为空，不影响其他应用结果 */
export async function loadSearchItems(ctx: WorkbenchUserCtx): Promise<WorkbenchSearchItem[]> {
  const results = await Promise.all(
    [...providers.values()].map(async (provider) => {
      try {
        return await provider(ctx);
      } catch {
        return [];
      }
    })
  );
  return results.flat();
}
