// @vitest-environment jsdom
import { beforeEach, describe, expect, it } from 'vitest';
import { applyTheme, getTheme, setTheme, THEMES } from './themes';

describe('界面主题', () => {
  beforeEach(() => {
    localStorage.clear();
    document.documentElement.removeAttribute('data-theme');
  });

  it('默认纸与墨，已保存主题优先', () => {
    expect(getTheme()).toBe('paper');
    localStorage.setItem('super-typing.theme', 'blueprint');
    expect(getTheme()).toBe('blueprint');
  });

  it('非法持久化值回退默认主题', () => {
    localStorage.setItem('super-typing.theme', 'unknown');
    expect(getTheme()).toBe('paper');
  });

  it('切换主题同步 html[data-theme] 并写入 localStorage', () => {
    setTheme('blueprint');
    expect(document.documentElement.dataset.theme).toBe('blueprint');
    expect(localStorage.getItem('super-typing.theme')).toBe('blueprint');

    applyTheme('paper');
    expect(document.documentElement.dataset.theme).toBe('paper');
  });

  it('清单包含全部可选主题 id', () => {
    expect(THEMES.map((item) => item.id)).toEqual(['paper', 'blueprint']);
  });
});
