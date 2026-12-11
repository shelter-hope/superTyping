import { useEffect, useState } from 'react';
import { getRoundComparison, type RoundComparison } from '@/services/stats';

/**
 * 结算页复盘对比：拿到 recordId 后再请求，失败时静默降级为 null（不影响结算主流程）。
 */
export function useRoundComparison(recordId?: number | null) {
  const [comparison, setComparison] = useState<RoundComparison | null>(null);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (!recordId) {
      setComparison(null);
      setLoading(false);
      return;
    }
    let active = true;
    setLoading(true);
    getRoundComparison(recordId)
      .then((data) => {
        if (active) setComparison(data);
      })
      .catch((error) => {
        console.warn('加载复盘对比失败:', error);
        if (active) setComparison(null);
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [recordId]);

  return { comparison, loading };
}
