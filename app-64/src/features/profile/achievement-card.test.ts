import { afterEach, describe, expect, it, vi } from 'vitest';
import type { AchievementCardInput } from '@/features/profile/achievement-card';
import {
  buildAchievementSummary,
  downloadAchievementCard,
  renderAchievementCard,
} from '@/features/profile/achievement-card';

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

/** 伪造 Canvas 2D 上下文：按字符数线性估算宽度，便于断言折行逻辑。 */
function createFakeContext(charWidth = 10) {
  return {
    fillStyle: '',
    strokeStyle: '',
    lineWidth: 0,
    textAlign: 'left',
    font: '',
    measureText: (text: string) => ({ width: text.length * charWidth }),
    fillRect: vi.fn(),
    strokeRect: vi.fn(),
    beginPath: vi.fn(),
    moveTo: vi.fn(),
    lineTo: vi.fn(),
    stroke: vi.fn(),
    fillText: vi.fn(),
  };
}

function createFakeCanvas(context: ReturnType<typeof createFakeContext> | null) {
  return {
    width: 0,
    height: 0,
    getContext: vi.fn(() => context),
    toBlob: vi.fn((callback: (blob: Blob | null) => void) => callback(new Blob(['png']))),
  };
}

/** 文本绘制调用里，签名行落在 1040 / 1084 / 1128 三个纵坐标。 */
function signatureLines(ctx: ReturnType<typeof createFakeContext>): string[] {
  const ys = [1040, 1084, 1128];
  return ctx.fillText.mock.calls
    .filter((call) => ys.includes(call[2] as number))
    .map((call) => call[0] as string);
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('renderAchievementCard', () => {
  it('输出 1080×1440 画布并绘制核心指标与排名', () => {
    const ctx = createFakeContext();
    const canvas = createFakeCanvas(ctx);
    vi.stubGlobal('document', { createElement: vi.fn(() => canvas) });

    const result = renderAchievementCard(
      makeInput({ generatedAt: new Date('2026-12-11T12:34:56Z') })
    );

    expect(result).toBe(canvas);
    expect(canvas.width).toBe(1080);
    expect(canvas.height).toBe(1440);
    const texts = ctx.fillText.mock.calls.map((call) => call[0]);
    expect(texts).toContain('键域 · KEYDOM');
    expect(texts).toContain('绘山雷霆');
    expect(texts).toContain('#12');
    expect(texts).toContain('96.5%');
    expect(texts).toContain('123,456');
    expect(texts).toContain('GENERATED 2026-12-11');
  });

  it('长昵称截断，排名缺失绘制占位符', () => {
    const ctx = createFakeContext();
    const canvas = createFakeCanvas(ctx);
    vi.stubGlobal('document', { createElement: vi.fn(() => canvas) });

    renderAchievementCard(
      makeInput({ displayName: '一二三四五六七八九十十一十二', ranking: null })
    );

    const texts = ctx.fillText.mock.calls.map((call) => call[0]);
    expect(texts).toContain('一二三四五六七八九十十一…');
    expect(texts).toContain('—');
  });

  it('签名按宽度折行，超出三行以省略号收尾', () => {
    const ctx = createFakeContext();
    const canvas = createFakeCanvas(ctx);
    vi.stubGlobal('document', { createElement: vi.fn(() => canvas) });

    renderAchievementCard(makeInput({ signature: '字'.repeat(400) }));

    const lines = signatureLines(ctx);
    expect(lines).toHaveLength(3);
    expect(lines[2].endsWith('…')).toBe(true);
    expect(lines[2]).toHaveLength(88);
  });

  it('短签名保持单行不截断', () => {
    const ctx = createFakeContext();
    const canvas = createFakeCanvas(ctx);
    vi.stubGlobal('document', { createElement: vi.fn(() => canvas) });

    renderAchievementCard(makeInput({ signature: '短签名' }));

    expect(signatureLines(ctx)).toEqual(['短签名']);
  });

  it('不支持 Canvas 时抛出可读错误', () => {
    const canvas = createFakeCanvas(null);
    vi.stubGlobal('document', { createElement: vi.fn(() => canvas) });

    expect(() => renderAchievementCard(makeInput())).toThrow('浏览器不支持 Canvas');
  });
});

describe('downloadAchievementCard', () => {
  it('生成 PNG 并以时间戳命名下载', async () => {
    const ctx = createFakeContext();
    const canvas = createFakeCanvas(ctx);
    const link = { href: '', download: '', click: vi.fn(), remove: vi.fn() };
    const appendChild = vi.fn();
    vi.stubGlobal('document', {
      createElement: vi.fn((tag: string) => (tag === 'canvas' ? canvas : link)),
      body: { appendChild },
    });
    const createObjectURL = vi.fn(() => 'blob:card');
    const revokeObjectURL = vi.fn();
    vi.stubGlobal('URL', { createObjectURL, revokeObjectURL });

    await downloadAchievementCard(
      makeInput({ generatedAt: new Date('2026-12-11T12:34:56Z') })
    );

    expect(createObjectURL).toHaveBeenCalledTimes(1);
    expect(link.href).toBe('blob:card');
    expect(link.download).toBe('keydom-achievement-thunder-20261211123456.png');
    expect(appendChild).toHaveBeenCalledWith(link);
    expect(link.click).toHaveBeenCalledTimes(1);
    expect(link.remove).toHaveBeenCalledTimes(1);
    expect(revokeObjectURL).toHaveBeenCalledWith('blob:card');
  });

  it('toBlob 返回空时抛错，不触发下载', async () => {
    const ctx = createFakeContext();
    const canvas = createFakeCanvas(ctx);
    canvas.toBlob = vi.fn((callback: (blob: Blob | null) => void) => callback(null));
    const link = { href: '', download: '', click: vi.fn(), remove: vi.fn() };
    vi.stubGlobal('document', {
      createElement: vi.fn((tag: string) => (tag === 'canvas' ? canvas : link)),
      body: { appendChild: vi.fn() },
    });
    vi.stubGlobal('URL', { createObjectURL: vi.fn(), revokeObjectURL: vi.fn() });

    await expect(downloadAchievementCard(makeInput())).rejects.toThrow('成就卡生成失败');
    expect(link.click).not.toHaveBeenCalled();
  });
});
