/**
 * aichat 会话列表（展示组件）：置顶/最近排序由服务端给定，本组件只渲染与选择。
 * 交互约定：点击切换会话；选中项高亮；空态引导新建会话。
 */
import { Loader2, MessageSquarePlus } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { ScrollArea } from '@/components/ui/scroll-area';
import { sessionTimeText } from './format';
import type { AiConversationItem } from '@/services/ai';

interface SessionListProps {
  sessions: AiConversationItem[];
  activeId: number | null;
  loading: boolean;
  error: string | null;
  onSelect: (conversationId: number) => void;
  onNew: () => void;
  onRetry: () => void;
}

export function SessionList({ sessions, activeId, loading, error, onSelect, onNew, onRetry }: SessionListProps) {
  return (
    <aside aria-label="会话列表" className="flex h-full w-full flex-col border-r border-border md:w-64">
      <div className="border-b border-border p-3">
        <Button variant="outline" size="sm" onClick={onNew} className="w-full gap-2">
          <MessageSquarePlus className="size-4" aria-hidden />
          新建会话
        </Button>
      </div>
      <ScrollArea className="min-h-0 flex-1">
        {loading ? (
          <p className="flex items-center gap-2 p-4 text-[13px] text-muted-foreground">
            <Loader2 className="size-4 animate-spin" aria-hidden />
            加载中…
          </p>
        ) : error ? (
          <div className="p-4">
            <p role="alert" className="text-[13px] text-destructive">{error}</p>
            <Button variant="ghost" size="sm" onClick={onRetry} className="mt-2">
              重试
            </Button>
          </div>
        ) : sessions.length === 0 ? (
          <p className="p-4 text-[13px] text-muted-foreground">还没有会话，点上方「新建会话」开始。</p>
        ) : (
          <ul className="divide-y divide-border">
            {sessions.map((session) => {
              const active = session.conversationId === activeId;
              return (
                <li key={session.conversationId}>
                  <button
                    type="button"
                    onClick={() => onSelect(session.conversationId)}
                    aria-current={active ? 'true' : undefined}
                    className={`block w-full px-3 py-3 text-left transition-colors hover:bg-muted/60 ${active ? 'bg-muted' : ''}`}
                  >
                    <span className="flex items-center justify-between gap-2">
                      <span className="truncate text-[13px] font-medium">
                        {session.isTop ? '📌 ' : ''}{session.title || '未命名会话'}
                      </span>
                      <span className="label-mono shrink-0 text-muted-foreground">
                        {sessionTimeText(session.lastMessageTime)}
                      </span>
                    </span>
                  </button>
                </li>
              );
            })}
          </ul>
        )}
      </ScrollArea>
    </aside>
  );
}
