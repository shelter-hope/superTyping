// @vitest-environment jsdom
/**
 * GameResultView 组件测试：概要/详细两种视图、排行与对比数据渲染、空态文案和按钮回调。
 */
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

vi.mock('@/components/stats/ErrorDistributionChart', () => ({ default: () => null }));

import { GameResultView } from './GameResultView';
import type { CharacterStat, GameStats } from '@/game/types';
import type { RoundComparison } from '@/services/stats';

const stats: GameStats = {
  mode: 'ENDLESS',
  score: 1234,
  round: 3,
  totalChars: 100,
  correctChars: 95,
  errorChars: 5,
  accuracy: 93.456,
  speed: 59.9,
  peakSpeed: 80,
  startTime: 0,
  currentTime: 90_000,
  monstersKilled: 7,
  longestStreak: 12,
  currentStreak: 0,
};

function charStat(patch: Partial<CharacterStat>): CharacterStat {
  return { char: 'a', correctCount: 1, errorCount: 0, accuracy: 1, lastUsed: 0, ...patch };
}

const characterStats: CharacterStat[] = [
  charStat({ char: 'a', correctCount: 2, errorCount: 1, accuracy: 2 / 3 }),
  charStat({ char: 'b', correctCount: 10, errorCount: 0, accuracy: 1 }),
  charStat({ char: ' ', correctCount: 1, errorCount: 4, accuracy: 0.2 }),
  charStat({ char: 'c', correctCount: 5, errorCount: 2, accuracy: 5 / 7 }),
];

function renderView(overrides: Partial<Parameters<typeof GameResultView>[0]> = {}) {
  const props = {
    stats,
    characterStats,
    uploadResult: { recordId: 1, currentDifficulty: 1.234 },
    comparison: null,
    comparisonLoading: false,
    showDetailedResult: false,
    onShowDetails: vi.fn(),
    onBackToSummary: vi.fn(),
    onRestart: vi.fn(),
    onBackToPrepare: vi.fn(),
    ...overrides,
  };
  render(<GameResultView {...props} />);
  return props;
}

afterEach(cleanup);

describe('features/game/components GameResultView', () => {
  it('概要视图渲染模式、核心指标与难度', () => {
    renderView();

    expect(screen.getByText('这一局，写完了。')).toBeTruthy();
    expect(screen.getByText(/无尽适应 · 共 3 轮 · 输入 100 个字符/)).toBeTruthy();
    expect(screen.getByText('1234')).toBeTruthy();
    expect(screen.getByText('93.5%')).toBeTruthy();
    expect(screen.getByText('59')).toBeTruthy();
    expect(screen.getByText('难度 Dt')).toBeTruthy();
    expect(screen.getByText('1.23')).toBeTruthy();
    expect(screen.getByText('空格')).toBeTruthy();
    expect(screen.getByText('错字集中在 2 个键上。')).toBeTruthy();
  });

  it('没有难度数据时展示轮次', () => {
    renderView({ uploadResult: null });
    expect(screen.getByText('轮次')).toBeTruthy();
    expect(screen.getByText('3')).toBeTruthy();
  });

  it('对比加载中与两种空样本文案', () => {
    const { unmount } = render(<GameResultView {...({ stats, characterStats, uploadResult: null, comparison: null, comparisonLoading: true, showDetailedResult: false, onShowDetails: vi.fn(), onBackToSummary: vi.fn(), onRestart: vi.fn(), onBackToPrepare: vi.fn() })} />);
    expect(screen.getByText('正在对比历史与同水平玩家…')).toBeTruthy();
    unmount();

    renderView({ comparison: { recordId: 1, historyGames: 0, peerGames: 0 } });
    expect(screen.queryByText('对比 · COMPARISON')).toBeNull();

    cleanup();
    renderView({ comparison: { recordId: 1, historyGames: 0, peerGames: 3, peerAvgScore: 90 } });
    expect(screen.getByText('这是本模式的第一局，暂无历史均值。')).toBeTruthy();
    expect(screen.getByText('同水平玩家 · 近 30 天 3 局')).toBeTruthy();

    cleanup();
    renderView({ comparison: { recordId: 1, historyGames: 2, peerGames: 0, historyAvgScore: 1000 } });
    expect(screen.getByText('个人历史 · 同模式 · 2 局')).toBeTruthy();
    expect(screen.getByText('样本不足，暂无同水平对比。')).toBeTruthy();
  });

  it('对比区块渲染均值、最佳与差值', () => {
    const comparison: RoundComparison = {
      recordId: 1,
      currentScore: 1234,
      currentAvgSpeed: 55,
      currentAvgAccuracy: 93.4,
      historyGames: 4,
      historyAvgScore: 1000,
      historyBestScore: 1500,
      historyAvgSpeed: 50,
      historyBestSpeed: 70,
      historyAvgAccuracy: 90,
      historyBestAccuracy: 98,
      peerGames: 6,
      peerAvgScore: 1100,
      peerAvgSpeed: 52,
      peerAvgAccuracy: 92,
      peerAccuracyBand: 5,
    };
    renderView({ comparison });

    expect(screen.getByText('个人历史 · 同模式 · 4 局')).toBeTruthy();
    expect(screen.getByText('同水平玩家 · 近 30 天 6 局')).toBeTruthy();
    expect(screen.getByText('+234')).toBeTruthy();
    expect(screen.getByText('+5')).toBeTruthy();
    expect(screen.getByText('+134')).toBeTruthy();
    expect(screen.getByText(/准确率相差 ≤ 5 个百分点/)).toBeTruthy();
  });

  it('概要视图按钮分别回调', () => {
    const props = renderView();
    fireEvent.click(screen.getByRole('button', { name: '再来一局' }));
    fireEvent.click(screen.getByRole('button', { name: '查看详细结果' }));
    fireEvent.click(screen.getByRole('button', { name: '返回配置' }));

    expect(props.onRestart).toHaveBeenCalledTimes(1);
    expect(props.onShowDetails).toHaveBeenCalledTimes(1);
    expect(props.onBackToPrepare).toHaveBeenCalledTimes(1);
  });

  it('详细视图渲染排行、样本门槛与返回概要', () => {
    const props = renderView({ showDetailedResult: true });

    expect(screen.getByText('详细结果')).toBeTruthy();
    expect(screen.getByText('易错字符 Top 10')).toBeTruthy();
    expect(screen.getByText('准确率最低 Top 10')).toBeTruthy();
    expect(screen.getByText('字符错误分布')).toBeTruthy();
    // 错误排行按错误次数降序：空格(4) 在 'c'(2) 与 'a'(1) 之前。
    const errorSection = screen.getByText('易错字符 Top 10').closest('section')!;
    expect(errorSection.textContent?.indexOf('空格')).toBeLessThan(errorSection.textContent!.indexOf('c准确率'));
    // 准确率排行要求样本量 ≥ 5，仅 'b'(10) 与 'c'(7) 入榜。
    const accuracySection = screen.getByText('准确率最低 Top 10').closest('section')!;
    expect(accuracySection.textContent).toContain('b');
    expect(accuracySection.textContent).not.toContain('a准确率');

    fireEvent.click(screen.getByRole('button', { name: '返回概要' }));
    expect(props.onBackToSummary).toHaveBeenCalledTimes(1);
  });

  it('详细视图在无错字与样本不足时展示空态', () => {
    renderView({
      showDetailedResult: true,
      stats: { ...stats, errorChars: 0 },
      characterStats: [charStat({ char: 'x', correctCount: 1, errorCount: 0 })],
    });
    expect(screen.getByText('这一局没有错字——下次可以更快一点。')).toBeTruthy();
    expect(screen.getByText('样本不足：每个字符至少输入 5 次才会入榜。')).toBeTruthy();
  });

  it('零输入时给出低置信诊断', () => {
    renderView({
      stats: { ...stats, totalChars: 0, errorChars: 0 },
      characterStats: [],
      uploadResult: null,
    });
    expect(screen.getByText('这一局没有输入记录。')).toBeTruthy();
  });
});
