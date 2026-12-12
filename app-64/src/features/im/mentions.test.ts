import { describe, expect, it } from 'vitest';
import type { GroupMemberDTO } from '@/types/chat';
import { ALL_LABEL, filterMentionCandidates, parseMentions } from './mentions';

function member(overrides: Partial<GroupMemberDTO> & Pick<GroupMemberDTO, 'userId'>): GroupMemberDTO {
  return {
    username: `user${overrides.userId}`,
    nickname: null,
    role: 2,
    muted: false,
    ...overrides,
  };
}

describe('im/mentions', () => {
  it('无 @ 字符时直接返回空结果', () => {
    const result = parseMentions('普通消息', [member({ userId: 1, nickname: '张三' })]);

    expect(result).toEqual({ userIds: [], all: false });
  });

  it('@全体成员 标记 all，且仍解析具体成员', () => {
    const result = parseMentions(`@${ALL_LABEL} 开会`, [member({ userId: 1, nickname: '张三' })]);

    expect(result.all).toBe(true);
    expect(result.userIds).toEqual([]);
  });

  it('昵称优先于用户名匹配', () => {
    const result = parseMentions('@张三 你好', [
      member({ userId: 1, username: 'zhangsan', nickname: '张三' }),
    ]);

    expect(result.userIds).toEqual([1]);
  });

  it('@张三 不会误命中 @张三丰（名称边界）', () => {
    const members = [member({ userId: 1, nickname: '张三' })];

    expect(parseMentions('@张三丰 你好', members).userIds).toEqual([]);
    expect(parseMentions('@张三 你好', members).userIds).toEqual([1]);
  });

  it('正则特殊字符按字面量匹配', () => {
    const members = [member({ userId: 2, nickname: 'a.b' })];

    expect(parseMentions('@a.b 看一下', members).userIds).toEqual([2]);
    expect(parseMentions('@axb 看一下', members).userIds).toEqual([]);
  });

  it('重复成员只返回一次用户 id，无名称成员跳过', () => {
    const result = parseMentions('@张三 @张三', [
      member({ userId: 3, nickname: '张三' }),
      member({ userId: 3, nickname: '张三' }),
      member({ userId: 4, username: '', nickname: '' }),
    ]);

    expect(result.userIds).toEqual([3]);
  });

  it('候选过滤排除自己、忽略大小写并最多返回 6 个', () => {
    const members = [
      member({ userId: 1, nickname: 'Alice' }),
      member({ userId: 2, nickname: 'alice2' }),
      member({ userId: 3, nickname: 'ALICE3' }),
      member({ userId: 4, nickname: 'alice4' }),
      member({ userId: 5, nickname: 'alice5' }),
      member({ userId: 6, nickname: 'alice6' }),
      member({ userId: 7, nickname: 'alice7' }),
      member({ userId: 8, username: '', nickname: '' }),
    ];

    const result = filterMentionCandidates('ALICE', members, 1);

    expect(result).toHaveLength(6);
    expect(result.map((item) => item.userId)).toEqual([2, 3, 4, 5, 6, 7]);
  });

  it('空查询返回全部可选成员（含上限）', () => {
    const result = filterMentionCandidates('', [member({ userId: 1 }), member({ userId: 2 })], 1);

    expect(result.map((item) => item.userId)).toEqual([2]);
  });
});
