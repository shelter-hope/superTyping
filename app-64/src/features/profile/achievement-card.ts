// 成就分享卡：把档案页的核心指标渲染成 1080×1440 的分享图，并提供文字版摘要。
// 纯前端能力，不新增后端接口；所有数值都来自档案页已加载的 UserStats，避免重复请求。
export interface AchievementCardInput {
  displayName: string;
  username: string;
  totalGames: number;
  averageAccuracy: number;
  bestScore: number;
  totalCharactersTyped: number;
  totalWordsTyped: number;
  ranking?: number | null;
  signature?: string | null;
  generatedAt?: Date;
}

const PAPER = '#F4F0E4';
const INK = '#1C1B18';
const MUTED = '#6C675A';
const ACCENT = '#A33A2B';

/** 文字版成就摘要：复制到社交平台时保留完整口径，排名缺失时自动省略。 */
export function buildAchievementSummary(input: AchievementCardInput): string {
  const lines = [
    '【键域 KeyDom · 训练成就】',
    `${input.displayName}（@${input.username}）`,
    `总对局 ${input.totalGames} 局｜平均准确率 ${input.averageAccuracy.toFixed(1)}%｜最高分 ${input.bestScore}`,
    `累计字符 ${input.totalCharactersTyped.toLocaleString('zh-CN')}｜累计词数 ${input.totalWordsTyped.toLocaleString('zh-CN')}`,
  ];
  if (input.ranking) {
    lines.push(`全站排名 #${input.ranking}`);
  }
  lines.push('每一次击键，都是可被度量的进步。');
  return lines.join('\n');
}

/** 将文字按最大宽度逐字折行；中文没有空格，只能按字符测量。 */
function wrapText(ctx: CanvasRenderingContext2D, text: string, maxWidth: number, maxLines: number): string[] {
  const lines: string[] = [];
  let current = '';
  for (const char of text) {
    const next = current + char;
    if (ctx.measureText(next).width > maxWidth && current) {
      lines.push(current);
      current = char;
      if (lines.length === maxLines) break;
    } else {
      current = next;
    }
  }
  if (lines.length < maxLines && current) {
    lines.push(current);
  }
  if (lines.length === maxLines && text.length > lines.join('').length) {
    lines[maxLines - 1] = `${lines[maxLines - 1].slice(0, -1)}…`;
  }
  return lines;
}

function drawRule(ctx: CanvasRenderingContext2D, y: number) {
  ctx.strokeStyle = 'rgba(28, 27, 24, 0.25)';
  ctx.lineWidth = 1;
  ctx.beginPath();
  ctx.moveTo(88, y);
  ctx.lineTo(992, y);
  ctx.stroke();
}

function drawMetric(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  label: string,
  value: string
) {
  ctx.fillStyle = MUTED;
  ctx.font = '500 22px "JetBrains Mono", Consolas, monospace';
  ctx.fillText(label, x, y);
  ctx.fillStyle = INK;
  ctx.font = '600 62px "JetBrains Mono", Consolas, monospace';
  ctx.fillText(value, x, y + 66);
}

/** 生成成就卡画布；字体回退到系统中文字体，保证 Windows/macOS 都能正常渲染。 */
export function renderAchievementCard(input: AchievementCardInput): HTMLCanvasElement {
  const canvas = document.createElement('canvas');
  canvas.width = 1080;
  canvas.height = 1440;
  const ctx = canvas.getContext('2d');
  if (!ctx) {
    throw new Error('浏览器不支持 Canvas，无法生成成就卡');
  }

  ctx.fillStyle = PAPER;
  ctx.fillRect(0, 0, canvas.width, canvas.height);

  // 双线边框：外粗内细，呼应站点纸墨风格
  ctx.strokeStyle = INK;
  ctx.lineWidth = 4;
  ctx.strokeRect(40, 40, 1000, 1360);
  ctx.lineWidth = 1;
  ctx.strokeRect(58, 58, 964, 1324);

  ctx.fillStyle = INK;
  ctx.textAlign = 'left';
  ctx.font = '500 24px "JetBrains Mono", Consolas, monospace';
  ctx.fillText('键域 · KEYDOM', 88, 126);

  ctx.textAlign = 'right';
  ctx.fillStyle = MUTED;
  ctx.font = '500 20px "JetBrains Mono", Consolas, monospace';
  ctx.fillText('ACHIEVEMENT CARD', 992, 126);

  ctx.textAlign = 'left';
  ctx.fillStyle = INK;
  ctx.font = '600 76px "Noto Serif SC", "Songti SC", "SimSun", serif';
  const name = input.displayName.length > 12 ? `${input.displayName.slice(0, 12)}…` : input.displayName;
  ctx.fillText(name, 88, 296);

  ctx.fillStyle = MUTED;
  ctx.font = '400 26px "JetBrains Mono", Consolas, monospace';
  ctx.fillText(`@${input.username}`, 88, 344);

  drawRule(ctx, 392);

  drawMetric(ctx, 88, 468, '总对局 / GAMES', `${input.totalGames}`);
  drawMetric(ctx, 560, 468, '平均准确率 / ACCURACY', `${input.averageAccuracy.toFixed(1)}%`);
  drawMetric(ctx, 88, 620, '最高分 / BEST SCORE', `${input.bestScore}`);
  drawMetric(ctx, 560, 620, '全站排名 / RANK', input.ranking ? `#${input.ranking}` : '—');

  drawRule(ctx, 748);

  ctx.fillStyle = MUTED;
  ctx.font = '500 20px "JetBrains Mono", Consolas, monospace';
  ctx.fillText('累计字符 / CHARACTERS', 88, 812);
  ctx.fillText('累计词数 / WORDS', 560, 812);

  ctx.fillStyle = INK;
  ctx.font = '600 44px "JetBrains Mono", Consolas, monospace';
  ctx.fillText(input.totalCharactersTyped.toLocaleString('zh-CN'), 88, 868);
  ctx.fillText(input.totalWordsTyped.toLocaleString('zh-CN'), 560, 868);

  ctx.fillStyle = ACCENT;
  ctx.font = '500 24px "Noto Serif SC", "Songti SC", serif';
  ctx.fillText('每一次击键，都是可被度量的进步。', 88, 972);

  if (input.signature) {
    ctx.fillStyle = MUTED;
    ctx.font = '400 26px "Noto Serif SC", "Songti SC", serif';
    const lines = wrapText(ctx, input.signature, 880, 3);
    lines.forEach((line, index) => ctx.fillText(line, 88, 1040 + index * 44));
  }

  drawRule(ctx, 1240);

  const generatedAt = input.generatedAt ?? new Date();
  ctx.fillStyle = MUTED;
  ctx.font = '400 20px "JetBrains Mono", Consolas, monospace';
  ctx.fillText(`GENERATED ${generatedAt.toISOString().slice(0, 10)}`, 88, 1298);
  ctx.textAlign = 'right';
  ctx.fillText('KeyDom · 键域', 992, 1298);
  ctx.textAlign = 'left';

  return canvas;
}

function formatStamp(date: Date): string {
  return date.toISOString().slice(0, 19).replace(/[-:T]/g, '');
}

/** 生成并下载 PNG；失败时抛错由调用方提示，不吞掉异常。 */
export async function downloadAchievementCard(input: AchievementCardInput): Promise<void> {
  const canvas = renderAchievementCard(input);
  const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/png'));
  if (!blob) {
    throw new Error('成就卡生成失败，请重试');
  }
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = `keydom-achievement-${input.username}-${formatStamp(input.generatedAt ?? new Date())}.png`;
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(url);
}
