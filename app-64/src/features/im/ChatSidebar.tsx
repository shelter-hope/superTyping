/**
 * IM 会话侧栏：聊天页左侧的会话列表（搜索、未读、@我、免打扰）。
 * 职责边界：只负责会话列表的取数与跳转；消息收发与线程渲染由 ChatThread / useChatSession 负责。
 * 数据源与消息中心一致（getConversations），并复用 IM 推送刷新，避免两个页面未读口径不一致。
 */
import { useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { BellOff, Loader2, Search } from 'lucide-react';
import SquareAvatar from '@/components/profile/SquareAvatar';
import type { MessageDTO } from '@/types/database';
import { getConversations } from '@/services/im';
import { useImSocket } from '@/hooks/use-im-socket';
import { SOCIAL_PATHS } from '@/workbench/appPaths';
import { useAuth } from '@/contexts/AuthContext';

interface ChatSidebarProps {
  /** 当前打开的单聊对象 id；群聊时为 0/undefined */
  activeFriendId?: number;
  /** 当前打开的群 id；单聊时为 0/undefined */
  activeGroupId?: number;
  /** 移动端点击会话后关闭抽屉 */
  onNavigate?: () => void;
}

/** 会话时间：当天显示时:分，其余显示月/日 */
function formatMoment(value?: string) {
  if (!value) return '';
  const date = new Date(value);
  const now = new Date();
  const sameDay = date.toDateString() === now.toDateString();
  return sameDay
    ? date.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })
    : date.toLocaleDateString('zh-CN', { month: 'numeric', day: 'numeric' });
}

export function ChatSidebar({ activeFriendId, activeGroupId, onNavigate }: ChatSidebarProps) {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [conversations, setConversations] = useState<MessageDTO[]>([]);
  const [loading, setLoading] = useState(true);
  const [keyword, setKeyword] = useState('');

  const load = useCallback(async () => {
    try {
      setConversations(await getConversations());
    } catch (error) {
      console.error('加载会话列表失败:', error);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (user) void load();
  }, [user, load]);

  // 新消息/撤回后刷新列表，保证侧栏未读与预览实时
  useImSocket((event) => {
    if (event.type === 'MESSAGE' || event.type === 'RECALL') void load();
  }, !!user);

  const filtered = useMemo(() => {
    const kw = keyword.trim().toLowerCase();
    if (!kw) return conversations;
    return conversations.filter((conv) => {
      const title = conv.conversationType === 2 ? conv.groupName : conv.senderName;
      return (title ?? '').toLowerCase().includes(kw);
    });
  }, [conversations, keyword]);

  function open(conv: MessageDTO) {
    const isGroup = conv.conversationType === 2 && !!conv.groupId;
    navigate(isGroup ? SOCIAL_PATHS.groupChat(conv.groupId!) : SOCIAL_PATHS.chat(conv.senderId));
    onNavigate?.();
  }

  function isActive(conv: MessageDTO) {
    const isGroup = conv.conversationType === 2 && !!conv.groupId;
    return isGroup ? conv.groupId === activeGroupId : conv.senderId === activeFriendId;
  }

  return (
    <div className="flex h-full min-h-0 flex-col border border-border bg-background">
      <div className="flex items-center justify-between gap-2 border-b border-border px-3 py-2.5">
        <span className="label-mono text-[12px]">会话 · CHATS</span>
        <span className="mono-num text-[12px] text-muted-foreground">{conversations.length}</span>
      </div>

      <label className="relative flex items-center border-b border-border">
        <Search className="pointer-events-none absolute left-2.5 size-3.5 text-muted-foreground" aria-hidden />
        <span className="sr-only">搜索会话</span>
        <input
          value={keyword}
          onChange={(event) => setKeyword(event.target.value)}
          placeholder="搜索会话"
          className="h-9 w-full bg-transparent pl-8 pr-2 text-[12.5px] outline-none placeholder:text-muted-foreground"
        />
      </label>

      <div className="min-h-0 flex-1 overflow-y-auto">
        {loading ? (
          <div className="flex items-center gap-2 px-3 py-6 text-muted-foreground">
            <Loader2 className="h-3.5 w-3.5 animate-spin" />
            <span className="label-mono text-[12px]">加载中</span>
          </div>
        ) : filtered.length === 0 ? (
          <p className="px-3 py-6 text-[12.5px] text-muted-foreground">
            {conversations.length === 0 ? '还没有会话，去好友名册发起聊天。' : '没有匹配的会话。'}
          </p>
        ) : (
          <ul className="divide-y divide-border">
            {filtered.map((conv) => {
              const isGroup = conv.conversationType === 2 && !!conv.groupId;
              const title = (isGroup ? conv.groupName : conv.senderName) ?? '未知会话';
              const active = isActive(conv);
              return (
                <li key={conv.conversationId ?? conv.id ?? `${conv.senderId}-${conv.groupId}`}>
                  <button
                    type="button"
                    onClick={() => open(conv)}
                    aria-current={active ? 'true' : undefined}
                    className={`flex w-full items-center gap-3 px-3 py-3 text-left transition-colors hover:bg-muted/40 ${
                      active ? 'bg-muted/60' : ''
                    }`}
                  >
                    <SquareAvatar name={title} />
                    <div className="min-w-0 flex-1">
                      <div className="flex items-baseline justify-between gap-2">
                        <span className="truncate font-serif text-[14px] leading-none">{title}</span>
                        {conv.sendTime && (
                          <span className="label-mono shrink-0 text-[12px] text-muted-foreground">
                            {formatMoment(conv.sendTime)}
                          </span>
                        )}
                      </div>
                      <div className="mt-1.5 flex items-baseline justify-between gap-2">
                        <p className="truncate text-[12px] leading-5 text-muted-foreground">
                          {conv.content || '暂无消息'}
                        </p>
                        <span className="flex shrink-0 items-center gap-1.5">
                          {isGroup && conv.hasMention && (conv.unreadCount ?? 0) > 0 && !conv.isMute && (
                            <span className="bg-foreground px-1 py-0.5 text-[11px] leading-none text-background">
                              @我
                            </span>
                          )}
                          {(conv.unreadCount ?? 0) > 0 && !conv.isMute && (
                            <span className="mono-num text-[12px] text-accent">{conv.unreadCount}</span>
                          )}
                          {conv.isMute && <BellOff className="h-3 w-3 text-muted-foreground" aria-label="免打扰" />}
                        </span>
                      </div>
                    </div>
                  </button>
                </li>
              );
            })}
          </ul>
        )}
      </div>
    </div>
  );
}
