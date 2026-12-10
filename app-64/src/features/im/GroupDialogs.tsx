/**
 * 群聊对话框集：CreateGroupDialog（建群）与 GroupManageDialog（群管理）。
 * 群管理覆盖公告编辑、成员名单、邀请好友、群主禁言/移出、退出/解散。
 * 管理操作仅前端按角色显隐，最终以服务端权限校验为准。
 */
import { useCallback, useEffect, useState } from 'react';
import { Loader2, ShieldBan, UserPlus } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import type { FriendResponseDTO, GroupDTO, GroupMemberDTO } from '@/types/database';
import {
  createGroup,
  dismissGroup,
  getGroupMembers,
  getMyGroups,
  inviteGroupMembers,
  quitGroup,
  removeGroupMember,
  setGroupMemberMute,
  updateGroupAnnouncement,
} from '@/services/im';
import { getFriendList } from '@/services/friends';

const GROUP_ROLE = { OWNER: 1 } as const;

/** 建群：群名 + 好友多选 */
export function CreateGroupDialog({
  open,
  onOpenChange,
  onCreated,
}: {
  open: boolean;
  onOpenChange: (v: boolean) => void;
  onCreated: (groupId: number) => void;
}) {
  const [name, setName] = useState('');
  const [friends, setFriends] = useState<FriendResponseDTO[]>([]);
  const [selected, setSelected] = useState<number[]>([]);
  const [loading, setLoading] = useState(false);
  const [creating, setCreating] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!open) return;
    setName('');
    setSelected([]);
    setError('');
    setLoading(true);
    getFriendList()
      .then(setFriends)
      .catch(() => setError('无法加载好友列表'))
      .finally(() => setLoading(false));
  }, [open]);

  function toggle(userId: number) {
    setSelected((prev) => (prev.includes(userId) ? prev.filter((id) => id !== userId) : [...prev, userId]));
  }

  async function handleCreate() {
    if (!name.trim() || creating) return;
    setCreating(true);
    setError('');
    try {
      const group = await createGroup(name.trim(), selected);
      onOpenChange(false);
      onCreated(group.id);
    } catch (e) {
      setError(e instanceof Error ? e.message : '创建失败，请稍后再试');
    } finally {
      setCreating(false);
    }
  }

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="rounded-none border-border bg-background sm:max-w-[420px]">
        <DialogHeader>
          <DialogTitle className="font-serif">创建群聊</DialogTitle>
          <DialogDescription className="text-[12px] text-muted-foreground">
            为群命名并选择初始成员（可跳过，建群后再邀请）。
          </DialogDescription>
        </DialogHeader>

        <input
          value={name}
          onChange={(e) => setName(e.target.value)}
          placeholder="群名称（必填，≤50字）"
          maxLength={50}
          className="h-10 w-full border border-border bg-background px-3 text-[13px] outline-none focus:ring-1 focus:ring-foreground/40"
        />

        {loading ? (
          <div className="flex justify-center py-6">
            <Loader2 className="h-4 w-4 animate-spin text-muted-foreground" />
          </div>
        ) : (
          <ul className="max-h-[240px] divide-y divide-border overflow-y-auto">
            {friends.length === 0 ? (
              <li className="py-6 text-center text-[12.5px] text-muted-foreground">暂无好友可邀请</li>
            ) : (
              friends.map((f) => (
                <li key={f.userId}>
                  <label className="flex cursor-pointer items-center gap-3 px-1 py-2.5 text-[13px] hover:bg-muted/40">
                    <input
                      type="checkbox"
                      checked={selected.includes(f.userId)}
                      onChange={() => toggle(f.userId)}
                      className="h-3.5 w-3.5 accent-foreground"
                    />
                    <span className="truncate">{f.username}</span>
                  </label>
                </li>
              ))
            )}
          </ul>
        )}

        {error && <p className="text-[12px] text-destructive">{error}</p>}
        <div className="flex justify-end gap-2">
          <Button variant="outline" className="rounded-none" onClick={() => onOpenChange(false)}>
            取消
          </Button>
          <Button className="rounded-none" disabled={!name.trim() || creating} onClick={handleCreate}>
            {creating && <Loader2 className="mr-1 h-3 w-3 animate-spin" />}
            创建
          </Button>
        </div>
      </DialogContent>
    </Dialog>
  );
}

/** 群管理：公告 / 成员 / 邀请 / 禁言 / 退出 / 解散 */
export function GroupManageDialog({
  groupId,
  open,
  onOpenChange,
  selfId,
  onChanged,
  onLeft,
}: {
  groupId: number;
  open: boolean;
  onOpenChange: (v: boolean) => void;
  selfId: number;
  onChanged: () => void;
  onLeft: () => void;
}) {
  const [group, setGroup] = useState<GroupDTO | null>(null);
  const [members, setMembers] = useState<GroupMemberDTO[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [announcementDraft, setAnnouncementDraft] = useState('');
  const [savingAnnouncement, setSavingAnnouncement] = useState(false);
  const [friends, setFriends] = useState<FriendResponseDTO[]>([]);
  const [inviting, setInviting] = useState<number[]>([]);

  const isOwner = group?.ownerId === selfId;

  const load = useCallback(async (): Promise<GroupMemberDTO[]> => {
    setLoading(true);
    setError('');
    try {
      const [groups, memberList] = await Promise.all([getMyGroups(), getGroupMembers(groupId)]);
      const current = groups.find((g) => g.id === groupId) ?? null;
      setGroup(current);
      setAnnouncementDraft(current?.announcement ?? '');
      setMembers(memberList);
      return memberList;
    } catch {
      setError('无法加载群信息');
      return [];
    } finally {
      setLoading(false);
    }
  }, [groupId]);

  useEffect(() => {
    if (!open) return;
    // 群信息加载后用最新成员名单过滤邀请列表，已在群中的好友不再出现
    load()
      .then((memberList) =>
        getFriendList()
          .then((list) => setFriends(list.filter((f) => !memberList.some((m) => m.userId === f.userId))))
          .catch(() => undefined)
      )
      .catch(() => undefined);
  }, [open, load]);

  async function act(action: () => Promise<unknown>) {
    try {
      await action();
      setError('');
      await load();
      onChanged();
    } catch (e) {
      setError(e instanceof Error ? e.message : '操作失败，请稍后再试');
    }
  }

  async function saveAnnouncement() {
    setSavingAnnouncement(true);
    await act(() => updateGroupAnnouncement(groupId, announcementDraft.trim()));
    setSavingAnnouncement(false);
  }

  async function leave(mode: 'quit' | 'dismiss') {
    const hint = mode === 'dismiss' ? '解散后群聊与消息将不可恢复，确定解散？' : '退出后需重新被邀请才能进群，确定退出？';
    if (!window.confirm(hint)) return;
    try {
      await (mode === 'dismiss' ? dismissGroup(groupId) : quitGroup(groupId));
      onOpenChange(false);
      onLeft();
    } catch (e) {
      setError(e instanceof Error ? e.message : '操作失败，请稍后再试');
    }
  }

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="rounded-none border-border bg-background sm:max-w-[480px]">
        <DialogHeader>
          <DialogTitle className="font-serif">群管理 · {group?.name ?? ''}</DialogTitle>
          <DialogDescription className="text-[12px] text-muted-foreground">
            {members.length} 名成员{isOwner ? ' · 你是群主' : ''}
          </DialogDescription>
        </DialogHeader>

        {loading ? (
          <div className="flex justify-center py-8">
            <Loader2 className="h-4 w-4 animate-spin text-muted-foreground" />
          </div>
        ) : (
          <div className="space-y-5">
            {/* 公告 */}
            <section>
              <p className="label-mono mb-2 text-[12px]">群公告</p>
              {isOwner ? (
                <div className="space-y-2">
                  <textarea
                    value={announcementDraft}
                    onChange={(e) => setAnnouncementDraft(e.target.value)}
                    maxLength={200}
                    rows={2}
                    placeholder="写下群公告（≤200字）"
                    className="w-full resize-none border border-border bg-background px-3 py-2 text-[13px] outline-none focus:ring-1 focus:ring-foreground/40"
                  />
                  <div className="flex justify-end">
                    <Button variant="outline" className="h-7 rounded-none px-3 text-[12px]" disabled={savingAnnouncement} onClick={saveAnnouncement}>
                      {savingAnnouncement && <Loader2 className="mr-1 h-3 w-3 animate-spin" />}
                      保存公告
                    </Button>
                  </div>
                </div>
              ) : (
                <p className="border-l-2 border-border bg-muted/40 px-3 py-2 text-[13px] text-muted-foreground">
                  {group?.announcement || '暂无公告'}
                </p>
              )}
            </section>

            {/* 成员名单 */}
            <section>
              <p className="label-mono mb-2 text-[12px]">成员</p>
              <ul className="max-h-[200px] divide-y divide-border overflow-y-auto">
                {members.map((m) => (
                  <li key={m.userId} className="flex items-center justify-between gap-3 px-1 py-2 text-[13px]">
                    <span className="flex min-w-0 items-center gap-2">
                      <span className="truncate">{m.nickname || m.username}</span>
                      {m.role === GROUP_ROLE.OWNER && (
                        <span className="border border-border px-1 text-[12px] leading-4 text-muted-foreground">群主</span>
                      )}
                      {m.muted && <span className="text-[12px] leading-4 text-destructive">已禁言</span>}
                    </span>
                    {isOwner && m.userId !== selfId && (
                      <span className="flex shrink-0 gap-2">
                        <button
                          type="button"
                          className="label-mono text-[12px] text-muted-foreground hover:text-foreground"
                          onClick={() => act(() => setGroupMemberMute(groupId, m.userId, !m.muted))}
                        >
                          <ShieldBan className="mr-0.5 inline h-3 w-3" />
                          {m.muted ? '解除禁言' : '禁言'}
                        </button>
                        <button
                          type="button"
                          className="label-mono text-[12px] text-muted-foreground hover:text-destructive"
                          onClick={() => act(() => removeGroupMember(groupId, m.userId))}
                        >
                          移出
                        </button>
                      </span>
                    )}
                  </li>
                ))}
              </ul>
            </section>

            {/* 邀请好友 */}
            <section>
              <p className="label-mono mb-2 text-[12px]">
                <UserPlus className="mr-1 inline h-3 w-3" />
                邀请好友
              </p>
              {friends.length === 0 ? (
                <p className="text-[12px] text-muted-foreground">没有可邀请的好友</p>
              ) : (
                <>
                  <ul className="max-h-[140px] divide-y divide-border overflow-y-auto">
                    {friends.map((f) => (
                      <li key={f.userId}>
                        <label className="flex cursor-pointer items-center gap-3 px-1 py-2 text-[13px] hover:bg-muted/40">
                          <input
                            type="checkbox"
                            checked={inviting.includes(f.userId)}
                            onChange={() =>
                              setInviting((prev) =>
                                prev.includes(f.userId) ? prev.filter((id) => id !== f.userId) : [...prev, f.userId]
                              )
                            }
                            className="h-3.5 w-3.5 accent-foreground"
                          />
                          <span className="truncate">{f.username}</span>
                        </label>
                      </li>
                    ))}
                  </ul>
                  <div className="mt-2 flex justify-end">
                    <Button
                      variant="outline"
                      className="h-7 rounded-none px-3 text-[12px]"
                      disabled={inviting.length === 0}
                      onClick={async () => {
                        await act(() => inviteGroupMembers(groupId, inviting));
                        setInviting([]);
                      }}
                    >
                      邀请（{inviting.length}）
                    </Button>
                  </div>
                </>
              )}
            </section>

            {/* 危险区 */}
            <section className="flex items-center justify-between border-t border-border pt-4">
              {isOwner ? (
                <Button variant="ghost" className="h-7 rounded-none px-2 text-[12px] text-destructive hover:text-destructive" onClick={() => leave('dismiss')}>
                  解散群聊
                </Button>
              ) : (
                <Button variant="ghost" className="h-7 rounded-none px-2 text-[12px] text-destructive hover:text-destructive" onClick={() => leave('quit')}>
                  退出群聊
                </Button>
              )}
            </section>
          </div>
        )}

        {error && <p className="text-[12px] text-destructive">{error}</p>}
      </DialogContent>
    </Dialog>
  );
}
