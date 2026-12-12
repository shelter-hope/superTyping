/**
 * 首页内容契约测试：机制/模式/怪物/按键文案的结构完整性与关键展示字段约束。
 * 首页仅做布局，这里防止静态内容被误删或字段缺失导致页面空块。
 */
import { describe, expect, it } from 'vitest';

import { KEYS, MECHANICS, MODES, MONSTERS } from './content';

describe('features/home content', () => {
  it('机制卡片按 01-03 顺序且文案齐备', () => {
    expect(MECHANICS.map((item) => item.index)).toEqual(['01', '02', '03']);
    MECHANICS.forEach((item) => {
      expect(item.title.length).toBeGreaterThan(0);
      expect(item.body.length).toBeGreaterThan(0);
      expect(item.data.length).toBeGreaterThan(0);
    });
  });

  it('模式卡片含要点列表与引导语', () => {
    expect(MODES.map((item) => item.index)).toEqual(['A', 'B']);
    MODES.forEach((item) => {
      expect(item.lead.length).toBeGreaterThan(0);
      expect(item.items.length).toBeGreaterThanOrEqual(3);
    });
  });

  it('怪物图鉴覆盖四种类型且分值/颜色使用主题变量', () => {
    expect(MONSTERS.map((item) => item.name)).toEqual(['普通型', '攻击型', '回避型', '智慧型']);
    MONSTERS.forEach((item) => {
      expect(item.points).toMatch(/\d+ 分/);
      expect(item.color.startsWith('hsl(var(--monster-')).toBe(true);
      expect(item.note.length).toBeGreaterThan(0);
    });
  });

  it('按键说明覆盖任意字符、取消锁定、输入法与大小写', () => {
    expect(KEYS.map((item) => item.keys.join(','))).toEqual(['A–Z', 'Tab', 'Shift', 'Caps']);
    KEYS.forEach((item) => expect(item.action.length).toBeGreaterThan(0));
  });
});
