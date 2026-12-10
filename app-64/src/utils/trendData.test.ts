import { describe, it, expect } from 'vitest';
import { roundTrendPointsToChartData, trendPointsToChartData } from './trendData';

describe('trendPointsToChartData', () => {
  it('returns empty array for null or undefined', () => {
    expect(trendPointsToChartData(null)).toEqual([]);
    expect(trendPointsToChartData(undefined)).toEqual([]);
  });

  it('returns empty array for empty array', () => {
    expect(trendPointsToChartData([])).toEqual([]);
  });

  it('maps backend trend points to chart data with defaults for missing fields', () => {
    const input = [
      { label: '2024-01-01', avgSpeed: 100, peakSpeed: 120, avgAccuracy: 0.9, peakAccuracy: 1, errorCount: 5 },
      { label: '2024-01-02', avgSpeed: 105 },
    ];
    const result = trendPointsToChartData(input);
    expect(result).toHaveLength(2);
    expect(result[0]).toEqual({
      date: '2024-01-01',
      avgSpeed: 100,
      peakSpeed: 120,
      avgAccuracy: 0.9,
      peakAccuracy: 1,
      errorCount: 5,
    });
    expect(result[1]).toEqual({
      date: '2024-01-02',
      avgSpeed: 105,
      peakSpeed: 0,
      avgAccuracy: 0,
      peakAccuracy: 0,
      errorCount: 0,
    });
  });

  it('preserves zero values', () => {
    const input = [{ label: 'day1', avgSpeed: 0, peakSpeed: 0, avgAccuracy: 0, peakAccuracy: 0, errorCount: 0 }];
    const result = trendPointsToChartData(input);
    expect(result[0].avgSpeed).toBe(0);
    expect(result[0].errorCount).toBe(0);
  });
});

describe('roundTrendPointsToChartData', () => {
  it('returns empty array for null or non-array', () => {
    expect(roundTrendPointsToChartData(null)).toEqual([]);
    expect(roundTrendPointsToChartData(undefined)).toEqual([]);
  });

  it('formats playedAt in local time and defaults missing metrics to zero', () => {
    const localIso = new Date(2026, 11, 10, 9, 5).toISOString();
    const result = roundTrendPointsToChartData([
      { recordId: 1, playedAt: localIso, avgSpeed: 210.4, avgAccuracy: 97.5, errorCount: 3 },
    ]);
    expect(result).toEqual([
      {
        date: '12-10 09:05',
        avgSpeed: 210.4,
        peakSpeed: 0,
        avgAccuracy: 97.5,
        peakAccuracy: 0,
        errorCount: 3,
      },
    ]);
  });

  it('keeps original string when playedAt cannot be parsed', () => {
    const result = roundTrendPointsToChartData([{ playedAt: 'not-a-date' }]);
    expect(result[0].date).toBe('not-a-date');
  });

  it('keeps an empty label when playedAt is missing', () => {
    const result = roundTrendPointsToChartData([{ avgSpeed: 100 }]);
    expect(result[0].date).toBe('');
  });
});
