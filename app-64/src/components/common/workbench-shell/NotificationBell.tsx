/**
 * Shell 通知中心（铃铛）：聚合系统通知与好友请求的未读态，WebSocket 事件驱动刷新。
 * 数据源为 services/im 与 services/friends 既有接口；下拉仅做摘要与跳转，完整处理留在消息中心页。
 */
import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Bell, UserPlus } from 'lucide-react';
import { useAuth } from '@/contexts/AuthContext';
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import { getSystemMessages, getUnreadCount } from '@/services/im';
import { getFriendRequests } from '@/services/friends';
import { useImSocket } from '@/hooks/use-im-socket';
import type { ImEvent } from '@/services/imSocket';
import type { MessageDTO } from '@/types/database';

/** 下拉中展示的系统通知条数上限（完整列表在消息中心页） */
const PREVIEW_LIMIT = 5;

export default function NotificationBell() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [notifications, setNotifications] = useState<MessageDTO[]>([]);
  const [friendRequestCount, setFriendRequestCount] = useState(0);
  // 私信未读数由 WS UNREAD 事件直接推送，避免全量重拉会话
  const [privateUnread, setPrivateUnread] = useState(0);

  const refresh = useCallback(async () => {
    // 旁路通知读取失败统一降级为空态：通知中心故障不得影响顶栏主功能
    try {
      const [messages, requests, unread] = await Promise.all([
        getSystemMessages(),
        getFriendRequests(),
        getUnreadCount(),
      ]);
      setNotifications(messages.filter((message) => message.type === 'notification'));
      setFriendRequestCount(requests.length);
      setPrivateUnread(unread);
    } catch {
      setNotifications([]);
      setFriendRequestCount(0);
      setPrivateUnread(0);
    }
  }, []);

  useEffect(() => {
    if (!user) {
      setNotifications([]);
      setFriendRequestCount(0);
      setPrivateUnread(0);
      return;
    }
    refresh();
  }, [user, refresh]);

  const onImEvent = useCallback(
    (event: ImEvent) => {
      if (event.type === 'UNREAD') {
        setPrivateUnread(event.count);
        return;
      }
      // 私聊/好友请求/群事件都可能改变通知聚合态，统一整量重拉（数据量小，保持实现简单）
      refresh();
    },
    [refresh]
  );
  useImSocket(onImEvent, !!user);

  if (!user) return null;

  const unreadCount = notifications.filter((message) => !message.isRead).length;
  const badge = unreadCount + friendRequestCount + privateUnread;
  const preview = notifications.slice(0, PREVIEW_LIMIT);

  const openMessages = () => navigate('/apps/social/messages');

  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <button
          type="button"
          aria-label={`通知中心，${badge} 条未处理`}
          className="relative flex size-9 items-center justify-center text-muted-foreground transition-colors hover:text-foreground"
        >
          <Bell className="size-4" />
          {badge > 0 && (
            <span className="mono-num absolute right-1 top-1 flex h-[15px] min-w-[15px] items-center justify-center bg-accent px-0.5 text-[12px] leading-none text-accent-foreground">
              {badge > 99 ? '99+' : badge}
            </span>
          )}
        </button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className="w-80">
        {friendRequestCount > 0 && (
          <DropdownMenuItem onSelect={openMessages}>
            <UserPlus className="mr-2 size-4" />
            <span>{friendRequestCount} 个好友请求待处理</span>
          </DropdownMenuItem>
        )}
        {friendRequestCount > 0 && notifications.length > 0 && <DropdownMenuSeparator />}
        {preview.length === 0 ? (
          <div className="px-3 py-4 text-[12.5px] text-muted-foreground">暂无系统通知。</div>
        ) : (
          preview.map((message) => (
            <DropdownMenuItem key={message.id} onSelect={openMessages}>
              <div className="min-w-0">
                <p className="truncate text-[13px]">
                  {!message.isRead && <span className="mr-1 inline-block size-1.5 rounded-full bg-accent align-middle" />}
                  {message.content}
                </p>
                <p className="mono-num mt-0.5 text-[12px] text-muted-foreground">{message.sendTime}</p>
              </div>
            </DropdownMenuItem>
          ))
        )}
        <DropdownMenuSeparator />
        <DropdownMenuItem onSelect={openMessages}>打开消息中心</DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}
