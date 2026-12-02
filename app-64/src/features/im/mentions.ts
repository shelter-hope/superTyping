import type { GroupMemberDTO } from '@/types/database';

const ALL_LABEL = '全体成员';

/**
 * 从消息文本解析 @提及：全名匹配群成员昵称/用户名，'@全体成员' 视为提及所有人。
 * 负向后瞻避免 @张三 误命中 @张三丰。
 */
export function parseMentions(
  content: string,
  members: GroupMemberDTO[]
): { userIds: number[]; all: boolean } {
  if (!content.includes('@')) return { userIds: [], all: false };
  const all = content.includes(`@${ALL_LABEL}`);
  const userIds: number[] = [];
  for (const member of members) {
    const name = member.nickname || member.username;
    if (!name) continue;
    const pattern = new RegExp(`@${name.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}(?![\\p{L}\\p{N}])`, 'u');
    if (pattern.test(content) && !userIds.includes(member.userId)) {
      userIds.push(member.userId);
    }
  }
  return { userIds, all };
}

/** 按输入片段过滤 @候选成员（排除自己）。 */
export function filterMentionCandidates(
  query: string,
  members: GroupMemberDTO[],
  selfId?: number
): GroupMemberDTO[] {
  const q = query.toLowerCase();
  return members
    .filter((m) => m.userId !== selfId)
    .filter((m) => {
      const name = m.nickname || m.username;
      if (!name) return false;
      return name.toLowerCase().includes(q);
    })
    .slice(0, 6);
}

export { ALL_LABEL };
