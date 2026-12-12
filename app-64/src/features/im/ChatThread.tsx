/**
 * IM 会话主体：单聊与群聊双形态的装配层。
 * 职责边界：持有 useChatSession 与页面级 UI 状态（搜索锚点、转发、群管理），
 * 消息渲染与写信栏分别下沉到 ChatMessageList / ChatComposer；页面只解析路由参数。
 */
import { useEffect, useRef, useState, type ReactNode } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { ArrowLeft, Loader2, UsersRound } from 'lucide-react';
import { PageBody, PageHeader } from '@/components/common/PageHeader';
import { Button } from '@/components/ui/button';
import { ScrollArea } from '@/components/ui/scroll-area';
import { useAuth } from '@/contexts/AuthContext';
import { cn } from '@/utils';
import type { MessageDTO } from '@/types/database';
import { downloadAttachmentAsFile } from './attachmentBlob';
import { ChatComposer } from './ChatComposer';
import { ChatMessageList } from './ChatMessageList';
import { ForwardDialog } from './ForwardDialog';
import { GroupManageDialog } from './GroupDialogs';
import { useChatSession } from './useChatSession';

const STATUS_TEXT = {
  idle: '未连接',
  connecting: '连接中…',
  open: '实时连接',
  closed: '连接断开，轮询中',
} as const;

interface ChatThreadProps {
  /** 单聊对象用户 id；群聊时为 0 */
  friendId: number;
  /** 群 id；单聊时为 0 */
  groupId: number;
  /** 作为聊天页右栏嵌入时去掉容器留白，由外层双栏布局控制尺寸 */
  embedded?: boolean;
}

/** 页面壳：独立路由时用 PageBody 统一留白，嵌入双栏时退化为普通容器 */
function Shell({
  embedded,
  className,
  children,
}: {
  embedded?: boolean;
  className?: string;
  children: ReactNode;
}) {
  return embedded ? (
    <div className={className}>{children}</div>
  ) : (
    <PageBody className={className}>{children}</PageBody>
  );
}

export function ChatThread({ friendId, groupId, embedded }: ChatThreadProps) {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  const {
    friend,
    group,
    members,
    isGroup,
    messages,
    input,
    setInput,
    loading,
    sending,
    friendTyping,
    imStatus,
    notifyTyping,
    handleSend,
    handleSticker,
    handleVoice,
    handleFile,
    handleRecall,
    quoteTarget,
    setQuoteTarget,
    jumpToMessage,
    reloadGroup,
    toast,
  } = useChatSession(user, friendId, groupId);

  const [forwardTarget, setForwardTarget] = useState<MessageDTO | null>(null);
  const [manageOpen, setManageOpen] = useState(false);
  // 搜索定位锚点：?msg= 中的消息 id，定位完成后清出 URL
  const anchorMsgId = Number(searchParams.get('msg') || 0);
  const [highlightId, setHighlightId] = useState(0);
  const jumpedRef = useRef(0);
  const scrollRef = useRef<HTMLDivElement>(null);
  // 群主禁言中的成员本地只读；服务端发送校验仍有兜底
  const iAmMuted = isGroup && members.some((m) => m.userId === user?.userId && m.muted);

  // 搜索定位：拉取锚点上下文窗口后滚动高亮；无论成败都把 msg 参数清出 URL
  useEffect(() => {
    if (!anchorMsgId || loading || jumpedRef.current === anchorMsgId) return;
    jumpedRef.current = anchorMsgId;
    jumpToMessage(anchorMsgId).then((ok) => {
      if (ok) setHighlightId(anchorMsgId);
      setSearchParams({}, { replace: true });
    });
  }, [anchorMsgId, loading, jumpToMessage, setSearchParams]);

  // 高亮锚点滚动至视口中央，3 秒后取消高亮
  useEffect(() => {
    if (!highlightId) return;
    const el = document.querySelector(`[data-mid="${highlightId}"]`);
    el?.scrollIntoView({ block: 'center', behavior: 'smooth' });
    const timer = window.setTimeout(() => setHighlightId(0), 3000);
    return () => window.clearTimeout(timer);
  }, [highlightId, messages]);

  useEffect(() => {
    if (scrollRef.current) {
      scrollRef.current.scrollTop = scrollRef.current.scrollHeight;
    }
  }, [messages]);

  async function saveFile(message: { content: string; attachmentName?: string }) {
    try {
      await downloadAttachmentAsFile(message.content, message.attachmentName || 'file');
    } catch {
      toast({ title: '下载失败', description: '无法下载文件', variant: 'destructive' });
    }
  }

  // 路由参数非法（缺 id）时 loading 永远不会结束，直接落到下方未找到分支
  if (loading && (friendId > 0 || groupId > 0)) {
    return (
      <Shell embedded={embedded}>
        <PageHeader
          eyebrow="对话 · THREAD"
          title={isGroup ? '群聊' : '单聊'}
          description="正在接入会话与历史消息。"
        />
        <div className="mt-10 flex items-center gap-3 border-t border-border pt-6">
          <Loader2 className="h-4 w-4 animate-spin text-muted-foreground" />
          <span className="label-mono text-[12px]">加载中 · LOADING</span>
        </div>
      </Shell>
    );
  }

  if (isGroup ? !group : !friend) {
    return (
      <Shell embedded={embedded}>
        <PageHeader
          eyebrow="对话 · THREAD"
          title={isGroup ? '群聊' : '单聊'}
          description={isGroup ? '未找到该群组。' : '未找到该用户。'}
        />
        <div className="mt-10 border-t border-border pt-8">
          <p className="text-[13px] text-muted-foreground">
            {isGroup
              ? '该群组可能已被解散，或你已不在群中。'
              : '这位用户可能已经不存在，或已被移除好友。'}
          </p>
          <Button className="mt-5" onClick={() => navigate('/apps/social/messages')}>
            返回消息中心
          </Button>
        </div>
      </Shell>
    );
  }

  return (
    <Shell
      embedded={embedded}
      className={cn(
        'flex min-h-[420px] flex-col',
        embedded ? 'h-[calc(100dvh-7rem)]' : 'h-[calc(100dvh-3.75rem)]'
      )}
    >
      <PageHeader
        eyebrow="对话 · THREAD"
        title={isGroup ? (group?.name ?? '群聊') : (friend?.username ?? '单聊')}
        description={
          isGroup ? `${members.length} 名成员 · ${STATUS_TEXT[imStatus]}` : STATUS_TEXT[imStatus]
        }
        actions={
          <>
            <Button variant="outline" onClick={() => navigate('/apps/social/messages')}>
              <ArrowLeft className="h-4 w-4" />
              消息中心
            </Button>
            {isGroup && (
              <Button variant="ghost" onClick={() => setManageOpen(true)}>
                <UsersRound className="h-4 w-4" />
                群管理
              </Button>
            )}
            {!isGroup && (
              <Button variant="ghost" onClick={() => navigate('/apps/social/friends')}>
                好友列表
              </Button>
            )}
          </>
        }
      />

      <div className="mt-6 flex min-h-0 flex-1 flex-col border border-border bg-background">
        {/* 身份 / 连接状态条 */}
        <div className="flex items-center justify-between gap-3 border-b border-border px-4 py-3 sm:px-5">
          <div className="flex items-center gap-2">
            <span
              aria-hidden
              className={`h-1.5 w-1.5 rounded-full ${
                imStatus === 'open' ? 'bg-accent' : 'bg-muted-foreground/40'
              }`}
            />
            <span className="label-mono text-[12px]">对话记录 · TRANSCRIPT</span>
          </div>
          <div className="flex items-center gap-4">
            {friendTyping && <span className="label-mono text-[12px] text-accent">正在输入…</span>}
            <span className="mono-num text-[12px] text-muted-foreground">
              共 {messages.length} 条
            </span>
          </div>
        </div>

        {/* 消息区 */}
        <ScrollArea ref={scrollRef} className="min-h-0 flex-1">
          <div className="mx-auto w-full max-w-3xl px-3 py-6 sm:px-5">
            <ChatMessageList
              messages={messages}
              userId={user?.userId}
              username={user?.username}
              isGroup={isGroup}
              members={members}
              friendName={friend?.username}
              highlightId={highlightId}
              onRecall={handleRecall}
              onQuote={setQuoteTarget}
              onForward={setForwardTarget}
              onSaveFile={saveFile}
            />
          </div>
        </ScrollArea>

        <ChatComposer
          input={input}
          setInput={setInput}
          sending={sending}
          iAmMuted={iAmMuted}
          isGroup={isGroup}
          members={members}
          userId={user?.userId}
          quoteTarget={quoteTarget}
          setQuoteTarget={setQuoteTarget}
          onSend={handleSend}
          onSticker={handleSticker}
          onVoice={handleVoice}
          onFile={handleFile}
          notifyTyping={notifyTyping}
        />
      </div>

      <ForwardDialog
        message={forwardTarget}
        open={!!forwardTarget}
        onOpenChange={(open) => {
          if (!open) setForwardTarget(null);
        }}
        onForwarded={() => toast({ title: '转发成功' })}
      />
      {isGroup && group && (
        <GroupManageDialog
          groupId={groupId}
          open={manageOpen}
          onOpenChange={setManageOpen}
          selfId={user?.userId ?? 0}
          onChanged={reloadGroup}
          onLeft={() => navigate('/apps/social/messages')}
        />
      )}
    </Shell>
  );
}
