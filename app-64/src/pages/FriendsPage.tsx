/**
 * 好友管理页面
 *
 * @description 管理好友列表，添加好友
 *
 * @features
 * - 好友列表展示
 * - 搜索用户
 * - 发送好友请求
 * - 删除好友
 * - 跳转到聊天
 *
 * 版式：纸与墨。左栏名册（发丝线分隔的行），右栏申请 / 黑名单 / 说明。
 */

import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { PageBody, PageHeader } from '@/components/common/PageHeader';
import { SOCIAL_PATHS } from '@/workbench/appPaths';
import { Button } from '@/components/ui/button';
import { MessageCircle, Trash2, Loader2, Ban, UserPlus } from 'lucide-react';
import { useAuth } from '@/contexts/AuthContext';
import { useToast } from '@/hooks/use-toast';
import { useImSocket } from '@/hooks/use-im-socket';
import SquareAvatar from '@/components/profile/SquareAvatar';
import { AddFriendDialog } from '@/features/social/AddFriendDialog';
import type { FriendRequestDTO, FriendResponseDTO } from '@/types/database';
import { getFriendList, deleteFriend, getFriendRequests, handleFriendRequest, blockFriend, unblockFriend, getBlockedFriends } from '@/services/friends';

/** 日期：月/日 时:分，等宽数字 */
function formatMoment(value?: string) {
  if (!value) return '';
  return new Date(value).toLocaleString('zh-CN', {
    month: 'numeric',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export default function FriendsPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const { toast } = useToast();
  const [friends, setFriends] = useState<FriendResponseDTO[]>([]);
  const [loading, setLoading] = useState(true);
  const [addDialogOpen, setAddDialogOpen] = useState(false);
  const [requests, setRequests] = useState<FriendRequestDTO[]>([]);
  const [blocked, setBlocked] = useState<FriendResponseDTO[]>([]);

  useImSocket((event) => {
    if (event.type === 'PRESENCE') {
      setFriends((prev) => prev.map((friend) =>
        friend.userId === event.userId ? { ...friend, isOnline: event.online } : friend
      ));
    }
    if (event.type === 'FRIEND_REQUEST') {
      loadRequests();
    }
  }, !!user);

  useEffect(() => {
    if (user) {
      loadFriends();
      loadRequests();
      loadBlocked();
    }
  }, [user]);

  async function loadFriends() {
    setLoading(true);
    try {
      const data = await getFriendList();
      setFriends(data);
    } catch (error) {
      console.error('加载好友列表失败:', error);
    } finally {
      setLoading(false);
    }
  }

  async function loadRequests() {
    try {
      setRequests(await getFriendRequests());
    } catch (error) {
      console.error('加载好友申请失败:', error);
    }
  }

  async function loadBlocked() {
    try {
      setBlocked(await getBlockedFriends());
    } catch (error) {
      console.error('加载拉黑列表失败:', error);
    }
  }

  async function onDeleteFriend(friendId: number) {
    if (!confirm('确定要删除这个好友吗？')) return;

    try {
      await deleteFriend(friendId);

      toast({
        title: '已删除好友',
      });

      loadFriends();
    } catch (error) {
      console.error('删除好友失败:', error);
      toast({
        title: '删除失败',
        description: '无法删除好友',
        variant: 'destructive',
      });
    }
  }

  async function onDecide(requestId: number, status: 'accepted' | 'rejected') {
    try {
      await handleFriendRequest(requestId, status);
      toast({ title: status === 'accepted' ? '已同意' : '已拒绝' });
      loadRequests();
      loadFriends();
    } catch (error) {
      toast({
        title: '操作失败',
        description: error instanceof Error ? error.message : '无法处理申请',
        variant: 'destructive',
      });
    }
  }

  async function onBlock(friendId: number) {
    if (!confirm('拉黑后对方不能再给你发消息。确定拉黑？')) return;
    try {
      await blockFriend(friendId);
      toast({ title: '已拉黑' });
      loadFriends();
      loadBlocked();
    } catch (error) {
      toast({
        title: '拉黑失败',
        description: error instanceof Error ? error.message : '无法拉黑',
        variant: 'destructive',
      });
    }
  }

  async function onUnblock(friendId: number) {
    try {
      await unblockFriend(friendId);
      toast({ title: '已解除拉黑' });
      loadFriends();
      loadBlocked();
    } catch (error) {
      toast({
        title: '解除失败',
        description: error instanceof Error ? error.message : '无法解除拉黑',
        variant: 'destructive',
      });
    }
  }

  function handleOpenChat(friendId: number) {
    navigate(SOCIAL_PATHS.chat(friendId));
  }

  if (loading) {
    return (
      <PageBody>
        <PageHeader
          eyebrow="关系 · ROSTER"
          title="好友"
          description="正在读取好友名单、待处理申请与黑名单。"
        />
        <div className="mt-10 flex items-center gap-3 border-t border-border pt-6">
          <Loader2 className="h-4 w-4 animate-spin text-muted-foreground" />
          <span className="label-mono text-[12px]">加载中 · LOADING</span>
        </div>
      </PageBody>
    );
  }

  return (
    <PageBody>
      <PageHeader
        eyebrow="关系 · ROSTER"
        title="好友"
        description={`共 ${friends.length} 位好友 · ${requests.length} 条待处理申请${
          blocked.length > 0 ? ` · ${blocked.length} 位已拉黑` : ''
        }`}
        actions={
          <>
            <Button onClick={() => setAddDialogOpen(true)}>
              <UserPlus className="h-4 w-4" />
              添加好友
            </Button>
            <AddFriendDialog open={addDialogOpen} onOpenChange={setAddDialogOpen} />
          </>
        }
      />

      <div className="mt-10 grid gap-10 lg:grid-cols-12 lg:gap-0">
        {/* ─── 左栏：名册 ─── */}
        <section className="lg:col-span-8 lg:pr-10">
          <div className="flex flex-wrap items-baseline justify-between gap-2 border-t border-border pt-4">
            <div>
              <p className="label-mono text-[12px]">名单 · ROSTER</p>
              <h2 className="mt-1 font-serif text-[17px] leading-none">全部好友</h2>
            </div>
            <span className="mono-num text-[12px] text-muted-foreground">
              {friends.length} 位
            </span>
          </div>

          {friends.length === 0 ? (
            <p className="mt-4 border-t border-border pt-8 text-[13px] text-muted-foreground">
              还没有好友。用右上角的「添加好友」搜索用户名。
            </p>
          ) : (
            <ul className="motion-stagger mt-3 divide-y divide-border border-t border-border">
              {friends.map((friend) => (
                <li key={friend.id ?? friend.userId} className="flex items-center gap-4 py-4">
                  <SquareAvatar name={friend.username} />
                  <div className="min-w-0 flex-1">
                    <p className="flex flex-wrap items-baseline gap-x-2 gap-y-1 font-serif text-[15px] leading-none">
                      <span className="truncate">{friend.username}</span>
                      <span
                        className={`label-mono text-[12px] ${
                          friend.isOnline ? 'text-success' : 'text-ink-tertiary'
                        }`}
                      >
                        {friend.isOnline ? '● 在线' : '○ 离线'}
                      </span>
                    </p>
                    <p className="mt-1.5 truncate text-[12px] leading-5 text-muted-foreground">
                      {friend.bio || `UID ${friend.userId} · 还没有个性签名`}
                    </p>
                  </div>
                  <div className="flex shrink-0 items-center gap-1">
                    <Button
                      size="sm"
                      variant="ghost"
                      onClick={() => handleOpenChat(friend.userId ?? friend.id)}
                    >
                      <MessageCircle className="h-3.5 w-3.5" />
                      <span className="hidden sm:inline">聊天</span>
                    </Button>
                    <Button
                      size="icon"
                      variant="ghost"
                      className="h-8 w-8"
                      aria-label={`拉黑 ${friend.username}`}
                      title="拉黑"
                      onClick={() => onBlock(friend.userId ?? friend.id)}
                    >
                      <Ban className="h-3.5 w-3.5" />
                    </Button>
                    <Button
                      size="icon"
                      variant="ghost"
                      className="h-8 w-8 text-muted-foreground hover:text-accent"
                      aria-label={`删除好友 ${friend.username}`}
                      title="删除好友"
                      onClick={() => onDeleteFriend(friend.userId ?? friend.id)}
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </Button>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </section>

        {/* ─── 右栏：申请 / 黑名单 / 说明 ─── */}
        <aside className="lg:col-span-4 lg:border-l lg:border-border lg:pl-8">
          <section>
            <div className="flex items-baseline justify-between gap-2 border-t border-border pt-4">
              <div>
                <p className="label-mono text-[12px]">请求 · REQUESTS</p>
                <h2 className="mt-1 font-serif text-[17px] leading-none">好友请求</h2>
              </div>
              <span className="mono-num text-[12px] text-muted-foreground">
                {requests.length} 条
              </span>
            </div>

            {requests.length === 0 ? (
              <p className="mt-4 border-t border-border pt-5 text-[12.5px] text-muted-foreground">
                没有待处理的申请。
              </p>
            ) : (
              <ul className="motion-stagger mt-3 divide-y divide-border border-t border-border">
                {requests.map((request) => (
                  <li key={request.id} className="py-4">
                    <div className="flex items-start gap-3">
                      <SquareAvatar name={request.senderName} size="sm" />
                      <div className="min-w-0 flex-1">
                        <p className="truncate font-serif text-[14px] leading-none">
                          {request.senderName}
                        </p>
                        <p className="mt-1.5 truncate text-[12px] text-muted-foreground">
                          {request.applyMessage || '请求添加你为好友'}
                        </p>
                        <p className="label-mono mt-1.5 text-[12px]">
                          {formatMoment(request.sendTime)}
                        </p>
                      </div>
                    </div>
                    <div className="mt-2.5 flex justify-end gap-2">
                      <Button size="sm" onClick={() => onDecide(request.id, 'accepted')}>
                        同意
                      </Button>
                      <Button
                        size="sm"
                        variant="outline"
                        onClick={() => onDecide(request.id, 'rejected')}
                      >
                        拒绝
                      </Button>
                    </div>
                  </li>
                ))}
              </ul>
            )}
          </section>

          {blocked.length > 0 && (
            <section className="mt-8">
              <div className="flex items-baseline justify-between gap-2 border-t border-border pt-4">
                <div>
                  <p className="label-mono text-[12px]">黑名单 · BLOCKED</p>
                  <h2 className="mt-1 font-serif text-[17px] leading-none">已拉黑</h2>
                </div>
                <span className="mono-num text-[12px] text-muted-foreground">
                  {blocked.length} 位
                </span>
              </div>
              <ul className="motion-stagger mt-3 divide-y divide-border border-t border-border">
                {blocked.map((friend) => (
                  <li
                    key={friend.userId}
                    className="flex items-center justify-between gap-3 py-2.5"
                  >
                    <span className="truncate text-[13px] text-muted-foreground">
                      {friend.username}
                    </span>
                    <Button
                      size="sm"
                      variant="ghost"
                      onClick={() => onUnblock(friend.userId)}
                    >
                      解除拉黑
                    </Button>
                  </li>
                ))}
              </ul>
            </section>
          )}

          <p className="pull-quote mt-8 text-[12px] leading-[1.9] text-muted-foreground">
            好友申请会实时推送。拉黑后对方发来的消息会被拒收，但不会通知对方。
          </p>
        </aside>
      </div>
    </PageBody>
  );
}
