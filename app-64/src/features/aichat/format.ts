/**
 * aichat 展示辅助纯函数：时间与气泡文案格式化（脱离 DOM 可测）。
 */

/** 会话列表时间文案：今天显示 HH:mm，今年显示 MM-DD，跨年显示完整日期。 */
export function sessionTimeText(value?: string): string {
  if (!value) return '';
  const time = new Date(value);
  if (Number.isNaN(time.getTime())) return '';
  const now = new Date();
  const pad = (n: number) => String(n).padStart(2, '0');
  if (time.toDateString() === now.toDateString()) {
    return `${pad(time.getHours())}:${pad(time.getMinutes())}`;
  }
  if (time.getFullYear() === now.getFullYear()) {
    return `${pad(time.getMonth() + 1)}-${pad(time.getDate())}`;
  }
  return `${time.getFullYear()}-${pad(time.getMonth() + 1)}-${pad(time.getDate())}`;
}

/** 失败回复气泡的占位文案（errorMsg 不出站，前端固定提示）。 */
export const FAILED_REPLY_TEXT = '本次回复生成失败，请重新发送';
