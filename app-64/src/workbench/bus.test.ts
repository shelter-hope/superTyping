import { afterEach, describe, expect, it, vi } from 'vitest';
import { wbBus } from './bus';

/**
 * 事件总线行为测试：分发定向性、多订阅、退订、异常隔离。
 * 测试事件经 declaration merging 临时登记，不污染生产事件登记表。
 */
declare module './bus' {
  interface WbBusEventMap {
    'test-hello': { msg: string };
    'test-count': { n: number };
  }
}

const spyConsole = vi.spyOn(console, 'error').mockImplementation(() => {});

afterEach(() => {
  spyConsole.mockClear();
});

describe('wbBus 事件总线', () => {
  it('emit 精确分发给 (appId, 事件名) 匹配的订阅者', () => {
    const received: string[] = [];
    wbBus.on('social', 'test-hello', (e) => received.push(e.msg));
    wbBus.emit('social', 'test-hello', { msg: 'hi' });

    expect(received).toEqual(['hi']);
  });

  it('不同 appId 或不同事件名互不串扰', () => {
    const a: string[] = [];
    const b: string[] = [];
    wbBus.on('social', 'test-hello', (e) => a.push(e.msg));
    wbBus.on('typing', 'test-hello', (e) => b.push(e.msg));
    // 该订阅者监听不同事件名：只要 test-hello 的广播不漏给它，即证明事件名维度隔离
    wbBus.on('social', 'test-count', () => a.push('wrong-event'));

    wbBus.emit('social', 'test-hello', { msg: 'only-a' });
    wbBus.emit('typing', 'test-hello', { msg: 'only-b' });

    expect(a).toEqual(['only-a']);
    expect(b).toEqual(['only-b']);
  });

  it('同一事件多订阅者均收到，退订函数生效且幂等', () => {
    const received: number[] = [];
    const unsub1 = wbBus.on('typing', 'test-count', (e) => received.push(e.n));
    const unsub2 = wbBus.on('typing', 'test-count', (e) => received.push(e.n * 10));

    wbBus.emit('typing', 'test-count', { n: 1 });
    unsub1();
    unsub1(); // 幂等：重复退订不抛错
    wbBus.emit('typing', 'test-count', { n: 2 });
    unsub2();
    wbBus.emit('typing', 'test-count', { n: 3 });

    expect(received).toEqual([1, 10, 20]);
  });

  it('无订阅者 emit 安全（空转）', () => {
    expect(() => wbBus.emit('lab', 'test-count', { n: 0 })).not.toThrow();
  });

  it('单订阅者异常不中断广播且有日志（非静默吞异常）', () => {
    const received: number[] = [];
    wbBus.on('typing', 'test-count', () => {
      throw new Error('boom');
    });
    wbBus.on('typing', 'test-count', (e) => received.push(e.n));

    wbBus.emit('typing', 'test-count', { n: 7 });

    expect(received).toEqual([7]);
    expect(spyConsole).toHaveBeenCalledWith(
      expect.stringContaining('typing::test-count'),
      expect.any(Error)
    );
  });
});
