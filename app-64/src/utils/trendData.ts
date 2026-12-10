/**
 * 趋势数据转换：后端 TrendPointDTO 列表 → 图表用 ChartData
 * 纯函数，便于单元测试
 */

export interface TrendPoint {
  label: string;
  avgSpeed?: number;
  peakSpeed?: number;
  avgAccuracy?: number;
  peakAccuracy?: number;
  gameCount?: number;
  errorCount?: number;
}

export interface ChartDataPoint {
  date: string;
  avgSpeed: number;
  peakSpeed: number;
  avgAccuracy: number;
  peakAccuracy: number;
  errorCount: number;
}

export function trendPointsToChartData(points: TrendPoint[] | null | undefined): ChartDataPoint[] {
  if (points == null || !Array.isArray(points)) return [];
  return points.map((p) => ({
    date: p.label ?? '',
    avgSpeed: p.avgSpeed ?? 0,
    peakSpeed: p.peakSpeed ?? 0,
    avgAccuracy: p.avgAccuracy ?? 0,
    peakAccuracy: p.peakAccuracy ?? 0,
    errorCount: p.errorCount ?? 0,
  }));
}

/** 单局趋势点（与后端 RoundTrendPointDTO 对齐） */
export interface RoundTrendPoint {
  recordId?: number;
  playedAt?: string;
  gameMode?: string;
  avgSpeed?: number;
  peakSpeed?: number;
  avgAccuracy?: number;
  peakAccuracy?: number;
  errorCount?: number;
}

/**
 * 逐局序列 → 图表数据：label 使用本地时区「MM-DD HH:mm」，便于回看单局。
 * 时间无法解析时回退原始字符串，避免整段序列因一条脏数据丢失。
 */
export function roundTrendPointsToChartData(
  points: RoundTrendPoint[] | null | undefined
): ChartDataPoint[] {
  if (points == null || !Array.isArray(points)) return [];
  return points.map((p) => ({
    date: formatPlayedAt(p.playedAt),
    avgSpeed: p.avgSpeed ?? 0,
    peakSpeed: p.peakSpeed ?? 0,
    avgAccuracy: p.avgAccuracy ?? 0,
    peakAccuracy: p.peakAccuracy ?? 0,
    errorCount: p.errorCount ?? 0,
  }));
}

function formatPlayedAt(value?: string): string {
  if (!value) return '';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`;
}
