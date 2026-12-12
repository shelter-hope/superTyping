/**
 * 界面主题：切换 html[data-theme]，由 index.css 里各主题的 CSS 变量整体换肤。
 * 不复制样式文件，只换设计令牌（颜色/字体/圆角/背景）；选择存 localStorage，刷新后保留。
 */
import { useSyncExternalStore } from 'react';

export type ThemeId = 'paper' | 'blueprint';

export interface ThemeOption {
  id: ThemeId;
  name: string;
  hint: string;
}

/** 可选主题清单：新增主题时在此登记，并在 index.css 补一段 [data-theme='<id>'] 令牌 */
export const THEMES: ThemeOption[] = [
  { id: 'paper', name: '纸与墨', hint: '暖白纸面 · 衬线标题' },
  { id: 'blueprint', name: '蓝图', hint: '冷灰底 · 无衬线 · 蓝色强调' },
];

const STORAGE_KEY = 'super-typing.theme';
const DEFAULT_THEME: ThemeId = 'paper';
const listeners = new Set<() => void>();

function isThemeId(value: string | null): value is ThemeId {
  return THEMES.some((theme) => theme.id === value);
}

export function getTheme(): ThemeId {
  try {
    const saved = window.localStorage.getItem(STORAGE_KEY);
    return isThemeId(saved) ? saved : DEFAULT_THEME;
  } catch {
    // 隐私模式下 localStorage 可能抛错，降级为默认主题而不是白屏
    return DEFAULT_THEME;
  }
}

export function applyTheme(id: ThemeId) {
  document.documentElement.dataset.theme = id;
}

export function setTheme(id: ThemeId) {
  try {
    window.localStorage.setItem(STORAGE_KEY, id);
  } catch {
    // 持久化失败不影响本次切换
  }
  applyTheme(id);
  listeners.forEach((listener) => listener());
}

/** 订阅主题变化，供 useTheme 与跨组件同步使用 */
export function subscribeTheme(listener: () => void) {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

/** 首屏渲染前调用，避免默认主题闪一下再切到用户主题 */
export function initTheme() {
  applyTheme(getTheme());
}

export function useTheme(): [ThemeId, (id: ThemeId) => void] {
  const theme = useSyncExternalStore(subscribeTheme, getTheme, () => DEFAULT_THEME);
  return [theme, setTheme];
}
