import { describe, expect, it, vi } from 'vitest';
import { InputHandler, isTypingKey } from './InputHandler';
import { MonsterEntity } from './Monster';
import type { GameEvent } from './types';

/** 构造最小键盘事件：InputHandler 只读取 key/修饰键与 preventDefault。 */
function key(name: string, extra: Record<string, unknown> = {}) {
  const event = {
    key: name,
    preventDefault: vi.fn(),
    ctrlKey: false,
    altKey: false,
    metaKey: false,
    ...extra,
  };
  return event as unknown as KeyboardEvent;
}

function monster(text: string, y = 100, type: 'NORMAL' | 'EVASIVE' = 'NORMAL') {
  return new MonsterEntity('m-' + text, text, type, 0, y, 100);
}

describe('game/InputHandler isTypingKey', () => {
  it('单字符与 Enter 属于输入键', () => {
    expect(isTypingKey({ key: 'a' })).toBe(true);
    expect(isTypingKey({ key: 'Enter' })).toBe(true);
  });

  it('组合键与功能键被排除', () => {
    expect(isTypingKey({ key: 'a', ctrlKey: true })).toBe(false);
    expect(isTypingKey({ key: 'a', altKey: true })).toBe(false);
    expect(isTypingKey({ key: 'a', metaKey: true })).toBe(false);
    ['Tab', 'Shift', 'CapsLock', '`', 'F2', 'ArrowUp'].forEach((name) => {
      expect(isTypingKey({ key: name })).toBe(false);
    });
  });
});

describe('game/InputHandler 英文输入', () => {
  it('逐字命中并锁定，消灭后解锁并上报击杀', () => {
    const handler = new InputHandler();
    const events: GameEvent[] = [];
    handler.setEventHandler((event) => events.push(event));
    const target = monster('abc');

    expect(handler.handleKeyDown(key('a'), [target])).toBe('correct');
    expect(handler.getLockedMonster()).toBe(target);
    expect(target.isLocked).toBe(true);

    expect(handler.handleKeyDown(key('b'), [target])).toBe('correct');
    expect(handler.handleKeyDown(key('c'), [target])).toBe('correct');

    expect(target.isAlive).toBe(false);
    expect(handler.getLockedMonster()).toBeNull();
    expect(events.map((event) => event.type)).toEqual([
      'MONSTER_HIT',
      'MONSTER_HIT',
      'MONSTER_HIT',
      'MONSTER_KILLED',
    ]);
  });

  it('优先锁定最靠近底部的候选怪兽', () => {
    const handler = new InputHandler();
    const higher = monster('abc', 10);
    const lower = monster('abc', 300);

    handler.handleKeyDown(key('a'), [higher, lower]);

    expect(handler.getLockedMonster()).toBe(lower);
    expect(higher.isLocked).toBe(false);
  });

  it('无匹配目标时上报空 expected 的输入错误', () => {
    const handler = new InputHandler();
    const events: GameEvent[] = [];
    handler.setEventHandler((event) => events.push(event));

    expect(handler.handleKeyDown(key('x'), [monster('abc')])).toBe('wrong');
    expect(events).toEqual([{ type: 'INPUT_ERROR', char: 'x', expected: '' }]);
  });

  it('已锁定时按当前字符判断对错', () => {
    const handler = new InputHandler();
    const events: GameEvent[] = [];
    handler.setEventHandler((event) => events.push(event));
    const target = monster('abc');

    handler.handleKeyDown(key('a'), [target]);
    expect(handler.handleKeyDown(key('x'), [target])).toBe('wrong');
    expect(events[events.length - 1]).toEqual({
      type: 'INPUT_ERROR',
      char: 'x',
      expected: 'b',
    });
  });

  it('回避型怪兽未命中且本次回避时上报 MONSTER_EVADED', () => {
    const handler = new InputHandler();
    const events: GameEvent[] = [];
    handler.setEventHandler((event) => events.push(event));
    const target = monster('abc', 100, 'EVASIVE');
    vi.spyOn(target, 'handleInput').mockReturnValue(false);
    vi.spyOn(target, 'wasLastInputEvaded').mockReturnValue(true);

    expect(handler.handleKeyDown(key('a'), [target])).toBe('wrong');
    expect(events).toEqual([
      expect.objectContaining({ type: 'MONSTER_EVADED' }),
    ]);
  });

  it('Tab 取消锁定并阻止默认行为', () => {
    const handler = new InputHandler();
    const target = monster('abc');
    handler.handleKeyDown(key('a'), [target]);

    const tab = key('Tab');
    expect(handler.handleKeyDown(tab, [target])).toBe('ignore');
    expect(tab.preventDefault).toHaveBeenCalled();
    expect(handler.getLockedMonster()).toBeNull();
    expect(target.isLocked).toBe(false);
  });
});

describe('game/InputHandler 大小写与输入模式', () => {
  it('Shift 按下时输入大写，释放后恢复小写', () => {
    const handler = new InputHandler();
    const upper = monster('A');
    const lower = monster('b');

    expect(handler.handleKeyDown(key('Shift'), [])).toBe('ignore');
    expect(handler.handleKeyDown(key('a'), [upper])).toBe('correct');

    handler.handleKeyUp(key('Shift'));
    expect(handler.handleKeyDown(key('b'), [lower])).toBe('correct');
  });

  it('CapsLock 切换大写，Shift 与 Caps 同时按下回到小写', () => {
    const handler = new InputHandler();
    const upper = monster('A');

    expect(handler.handleKeyDown(key('CapsLock'), [])).toBe('ignore');
    expect(handler.handleKeyDown(key('a'), [upper])).toBe('correct');

    handler.handleKeyDown(key('Shift'), []);
    const lower = monster('b');
    expect(handler.handleKeyDown(key('b'), [lower])).toBe('correct');
  });

  it('`/F2 切换中英文模式并清空缓冲', () => {
    const handler = new InputHandler();
    const toggle = key('`');

    expect(handler.handleKeyDown(toggle, [])).toBe('ignore');
    expect(toggle.preventDefault).toHaveBeenCalled();
    expect(handler.getInputMode()).toBe('CHINESE');

    expect(handler.handleKeyDown(key('n'), [])).toBe('ignore');
    expect(handler.getChineseBuffer()).toBe('n');

    expect(handler.handleKeyDown(key('F2'), [])).toBe('ignore');
    expect(handler.getInputMode()).toBe('ENGLISH');
    expect(handler.getChineseBuffer()).toBe('');
  });

  it('中文模式空格发射缓冲区并处理无匹配输入', () => {
    const handler = new InputHandler();
    handler.toggleInputMode();

    const space = key(' ');
    expect(handler.handleKeyDown(space, [])).toBe('ignore');
    expect(space.preventDefault).toHaveBeenCalled();

    handler.handleKeyDown(key('n'), []);
    handler.handleKeyDown(key('i'), []);
    expect(handler.getChineseBuffer()).toBe('ni');

    expect(handler.handleKeyDown(key(' '), [])).toBe('wrong');
    expect(handler.getChineseBuffer()).toBe('');
  });

  it('reset 恢复英文模式并清空全部临时状态', () => {
    const handler = new InputHandler();
    const target = monster('abc');
    handler.handleKeyDown(key('a'), [target]);
    handler.handleKeyDown(key('Shift'), []);
    handler.handleKeyDown(key('CapsLock'), []);
    handler.toggleInputMode();
    handler.handleKeyDown(key('n'), []);

    handler.reset();

    expect(handler.getInputMode()).toBe('ENGLISH');
    expect(handler.getChineseBuffer()).toBe('');
    expect(handler.getLockedMonster()).toBeNull();
    expect(target.isLocked).toBe(false);
  });
});
