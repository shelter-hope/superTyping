import { describe, expect, it } from 'vitest';
import type { AchievementCardInput } from '@/features/profile/achievement-card';
import { buildAchievementSummary } from '@/features/profile/achievement-card';

function makeInput(overrides: Partial<AchievementCardInput> = {}): AchievementCardInput {
  return {
    displayName: '绘山雷霆',
    username: 'thunder',
    totalGames: 120,
    averageAccuracy: 96.45,
    bestScore: 8800,
    totalCharactersTyped: 123456,
    totalWordsTyped: 2048,
    ranking: 12,
    ...overrides,
  };
}

describe('buildAchievementSummary', () => {
  it('包含档案核心指标与固定口径', () => {
    const summary = buildAchievementSummary(makeInput());

    expect(summary).toContain('键域 KeyDom');
    expect(summary).toContain('绘山雷霆（@thunder）');
    expect(summary).toContain('总对局 120 局');
    expect(summary).toContain('平均准确率 96.5%');
    expect(summary).toContain('最高分 8800');
    expect(summary).toContain('累计字符 123,456');
    expect(summary).toContain('累计词数 2,048');
    expect(summary).toContain('全站排名 #12');
    expect(summary).toContain('每一次击键');
  });

  it('没有排名时省略排名行', () => {
    const summary = buildAchievementSummary(makeInput({ ranking: null }));

    expect(summary).not.toContain('全站排名');
  });

  it('零数据也能生成可读文案', () => {
    const summary = buildAchievementSummary(
      makeInput({
        totalGames: 0,
        averageAccuracy: 0,
        bestScore: 0,
        totalCharactersTyped: 0,
        totalWordsTyped: 0,
        ranking: null,
      })
    );

    expect(summary).toContain('总对局 0 局');
    expect(summary).toContain('平均准确率 0.0%');
  });
});
