/**
 * 准备页词库数据源：自定义词库 + 系统词库并联加载。
 * 职责边界：系统词库失败不影响自定义词库展示（降级为空列表），与页面原行为一致。
 */
import { useEffect, useState } from 'react';
import { getUserDictionaries, getSystemDictionaries } from '@/services/dictionary';
import type { CustomDictionary, SystemDictionary } from '@/types/database';

export function usePrepareDictionaries(userId: number | undefined) {
  const [dictionaries, setDictionaries] = useState<CustomDictionary[]>([]);
  const [systemDictionaries, setSystemDictionaries] = useState<SystemDictionary[]>([]);

  useEffect(() => {
    if (!userId) return;
    let cancelled = false;
    void (async () => {
      try {
        const [data, system] = await Promise.all([
          getUserDictionaries(),
          getSystemDictionaries().catch(() => [] as SystemDictionary[]),
        ]);
        if (cancelled) return;
        setDictionaries(data);
        setSystemDictionaries(system);
      } catch (error) {
        console.error('加载词库失败:', error);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [userId]);

  return { dictionaries, systemDictionaries };
}
