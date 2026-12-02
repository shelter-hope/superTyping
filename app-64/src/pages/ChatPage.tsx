/**
 * 聊天页面壳：单聊与群聊双形态。会话编排在 features/im/useChatSession。
 *
 * 版式：纸与墨。顶部身份条 + 发丝线对话记录 + 底部固定写信栏。
 * 群形态额外提供：群管理入口、@提及候选、禁言只读；
 * 通用能力：语音条、引用回复、转发、搜索定位（?msg= 锚点高亮）。
 */

import { useEffect, useRef, useState } from 'react';
import { useParams, useNavigate, useSearchParams } from 'react-router-dom';
import { PageBody, PageHeader } from '@/components/common/PageHeader';
import { Button } from '@/components/ui/button';
import { Textarea } from '@/components/ui/textarea';
import { Avatar, AvatarFallback } from '@/components/ui/avatar';
import { ScrollArea } from '@/components/ui/scroll-area';
import {
  ArrowLeft,
  FileText,
  Forward,
  Loader2,
  Mic,
  Paperclip,
  Reply,
  Send,
  Smile,
  Square,
  Undo2,
  UsersRound,
  X,
} from 'lucide-react';
import { useAuth } from '@/contexts/AuthContext';
import type { MessageDTO } from '@/types/database';
import { downloadAttachmentAsFile, useAttachmentObjectUrl } from '@/features/im/attachmentBlob';
import { canRecall, previewText } from '@/features/im/messageMerge';
import { useChatSession } from '@/features/im/useChatSession';
import { isSticker, stickerSrc } from '@/features/im/stickers';
import { useVoiceRecorder } from '@/features/im/useVoiceRecorder';
import { VoiceBubble, StickerImage } from '@/features/im/mediaBubbles';
import { StickerPanel } from '@/features/im/StickerPanel';
import { ForwardDialog } from '@/features/im/ForwardDialog';
import { GroupManageDialog } from '@/features/im/GroupDialogs';
import { ALL_LABEL, filterMentionCandidates } from '@/features/im/mentions';

const STATUS_TEXT = {
  idle: '未连接',
  connecting: '连接中…',
  open: '实时连接',
  closed: '连接断开，轮询中',
} as const;

function ChatImage({ attachmentId }: { attachmentId: string }) {
  const url = useAttachmentObjectUrl(attachmentId);
  if (!url) return <span className="text-sm text-muted-foreground">图片加载中</span>;
  return <img src={url} alt="聊天图片" className="max-h-48 max-w-full rounded-[2px]" />;
}

export default function ChatPage() {
  const { friendId, groupId } = useParams<{ friendId?: string; groupId?: string }>();
  const { user } = useAuth();
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  const fId = friendId ? parseInt(friendId, 10) : 0;
  const gId = groupId ? parseInt(groupId, 10) : 0;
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
  } = useChatSession(user, fId, gId);

  const [stickerOpen, setStickerOpen] = useState(false);
  const [forwardTarget, setForwardTarget] = useState<MessageDTO | null>(null);
  const [manageOpen, setManageOpen] = useState(false);
  // 搜索定位锚点：?msg= 中的消息 id，定位完成后清出 URL
  const anchorMsgId = Number(searchParams.get('msg') || 0);
  const [highlightId, setHighlightId] = useState(0);
  const jumpedRef = useRef(0);
  const recorder = useVoiceRecorder((file) => handleVoice(file));
  const scrollRef = useRef<HTMLDivElement>(null);
  const textareaRef = useRef<HTMLTextAreaElement>(null);
  const fileRef = useRef<HTMLInputElement>(null);
  // 群主禁言中的成员本地只读；服务端发送校验仍有兜底
  const iAmMuted = isGroup && members.some((m) => m.userId === user?.userId && m.muted);

  // 群聊 @ 候选：输入末尾出现 @query（不含空白且 ≤20 字）时弹出
  const atIndex = isGroup ? input.lastIndexOf('@') : -1;
  const mentionQuery = atIndex >= 0 ? input.slice(atIndex + 1) : '';
  const mentionActive =
    isGroup && atIndex >= 0 && mentionQuery.length <= 20 && !/\s/.test(mentionQuery);
  const mentionCandidates = mentionActive
    ? filterMentionCandidates(mentionQuery, members, user?.userId)
    : [];

  function pickMention(name: string) {
    if (atIndex < 0) return;
    setInput(input.slice(0, atIndex) + '@' + name + ' ');
    textareaRef.current?.focus();
  }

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

  useEffect(() => {
    if (textareaRef.current && !sending) {
      textareaRef.current.focus();
    }
  }, [sending]);

  async function saveFile(message: { content: string; attachmentName?: string }) {
    try {
      await downloadAttachmentAsFile(message.content, message.attachmentName || 'file');
    } catch {
      toast({ title: '下载失败', description: '无法下载文件', variant: 'destructive' });
    }
  }

  function handleKeyDown(e: React.KeyboardEvent<HTMLTextAreaElement>) {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault();
      handleSend();
    }
  }

  // 路由参数非法（缺 id）时 loading 永远不会结束，直接落到下方未找到分支
  if (loading && (fId > 0 || gId > 0)) {
    return (
      <PageBody>
        <PageHeader
          eyebrow="对话 · THREAD"
          title={isGroup ? '群聊' : '单聊'}
          description="正在接入会话与历史消息。"
        />
        <div className="mt-10 flex items-center gap-3 border-t border-border pt-6">
          <Loader2 className="h-4 w-4 animate-spin text-muted-foreground" />
          <span className="label-mono text-[12px]">载入中 · LOADING</span>
        </div>
      </PageBody>
    );
  }

  if (isGroup ? !group : !friend) {
    return (
      <PageBody>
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
      </PageBody>
    );
  }

  return (
    <PageBody className="flex h-[calc(100dvh-3.75rem)] min-h-[420px] flex-col">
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
            {friendTyping && (
              <span className="label-mono text-[12px] text-accent">正在输入…</span>
            )}
            <span className="mono-num text-[12px] text-muted-foreground">
              共 {messages.length} 条
            </span>
          </div>
        </div>

        {/* 消息区 */}
        <ScrollArea ref={scrollRef} className="min-h-0 flex-1">
          <div className="mx-auto w-full max-w-3xl px-3 py-6 sm:px-5">
            {messages.length === 0 ? (
              <div className="border-y border-border py-10 text-center">
                <p className="label-mono text-[12px]">还没有消息 · NO MESSAGE</p>
                <p className="mt-2 text-[13px] text-muted-foreground">
                  发送第一条消息开始聊天吧。
                </p>
              </div>
            ) : (
              <div className="space-y-6">
                {messages.map((message) => {
                  const isMe = message.senderId === user!.userId;
                  const senderName = isMe
                    ? (user?.username || '我')
                    : (message.senderName ||
                      (isGroup
                        ? members.find((m) => m.userId === message.senderId)?.username
                        : (friend?.username ?? '对方')) ||
                      '对方');
                  const rowHighlighted = highlightId === message.id;
                  return (
                    <div
                      key={message.clientMsgId || message.id}
                      data-mid={message.id > 0 ? message.id : undefined}
                      className={`group -mx-2 flex gap-3 rounded-[2px] px-2 py-1 transition-colors ${
                        isMe ? 'flex-row-reverse' : 'flex-row'
                      } ${rowHighlighted ? 'bg-accent/20' : ''}`}
                    >
                      <Avatar className="h-8 w-8 shrink-0">
                        <AvatarFallback
                          className={
                            isMe ? 'bg-foreground text-[12px] text-background' : 'bg-muted text-[12px]'
                          }
                        >
                          {senderName[0]?.toUpperCase() || '?'}
                        </AvatarFallback>
                      </Avatar>
                      <div
                        className={`flex max-w-[85%] flex-col gap-1.5 sm:max-w-[75%] ${
                          isMe ? 'items-end' : 'items-start'
                        }`}
                      >
                        {isGroup && !isMe && (
                          <span className="label-mono text-[12px] text-muted-foreground">
                            {senderName}
                          </span>
                        )}
                        {!message.recalled && message.quoteMessageId && message.quotePreview && (
                          <div
                            className={`max-w-full border-l-2 px-2 py-1 text-[12px] ${
                              isMe
                                ? 'border-background/40 text-background/70'
                                : 'border-border text-muted-foreground'
                            }`}
                          >
                            {message.quotePreview}
                          </div>
                        )}
                        <div
                          className={`rounded-[2px] px-4 py-3 ${
                            isMe ? 'bg-foreground text-background' : 'bg-muted text-foreground'
                          }`}
                        >
                          {message.recalled ? (
                            <p className="text-[13px] italic opacity-70">已撤回</p>
                          ) : message.type === 'emoji' ? (
                            isSticker(message.content) ? (
                              <img
                                src={stickerSrc(message.content)}
                                alt={message.content}
                                className="h-16 w-16"
                              />
                            ) : (
                              <span className="text-[30px] leading-none">{message.content}</span>
                            )
                          ) : message.type === 'sticker' ? (
                            <StickerImage attachmentId={message.content} />
                          ) : message.type === 'voice' ? (
                            <VoiceBubble attachmentId={message.content} mine={isMe} />
                          ) : message.type === 'image' ? (
                            <ChatImage attachmentId={message.content} />
                          ) : message.type === 'file' ? (
                            <button
                              type="button"
                              className="flex items-center gap-2 text-[13px] underline"
                              onClick={() => saveFile(message)}
                            >
                              <FileText className="h-4 w-4" />
                              <span>{message.attachmentName || '文件'}</span>
                            </button>
                          ) : (
                            <p className="whitespace-pre-wrap break-words text-[13.5px] leading-relaxed">
                              {message.content}
                            </p>
                          )}
                        </div>
                        <div className="flex items-center gap-2">
                          <span className="label-mono text-[12px]">
                            {new Date(message.sendTime).toLocaleTimeString('zh-CN', {
                              hour: '2-digit',
                              minute: '2-digit',
                            })}
                          </span>
                          {isMe && !message.recalled && (
                            <span
                              className={`label-mono text-[12px] ${
                                message.isRead ? 'text-muted-foreground' : 'text-accent'
                              }`}
                            >
                              {message.isRead ? '已读' : '未读'}
                            </span>
                          )}
                          {user && canRecall(message, user.userId) && (
                            <Button
                              variant="ghost"
                              size="sm"
                              className="h-6 px-1.5 text-[12px] text-muted-foreground"
                              onClick={() => handleRecall(message)}
                            >
                              <Undo2 className="mr-0.5 h-3 w-3" />
                              撤回
                            </Button>
                          )}
                          {message.id > 0 && !message.recalled && (
                            <>
                              <Button
                                variant="ghost"
                                size="sm"
                                className="h-6 px-1.5 text-[12px] text-muted-foreground opacity-100 transition-opacity hover:text-foreground focus-visible:opacity-100 sm:opacity-0 sm:group-hover:opacity-100"
                                onClick={() => setQuoteTarget(message)}
                              >
                                <Reply className="mr-0.5 h-3 w-3" />
                                引用
                              </Button>
                              <Button
                                variant="ghost"
                                size="sm"
                                className="h-6 px-1.5 text-[12px] text-muted-foreground opacity-100 transition-opacity hover:text-foreground focus-visible:opacity-100 sm:opacity-0 sm:group-hover:opacity-100"
                                onClick={() => setForwardTarget(message)}
                              >
                                <Forward className="mr-0.5 h-3 w-3" />
                                转发
                              </Button>
                            </>
                          )}
                        </div>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        </ScrollArea>

        {/* 写信栏 */}
        <div className="relative border-t border-border bg-card p-3 sm:p-4">
          <div className="mb-2 flex items-center justify-between gap-3">
            <span className="label-mono text-[12px]">输入 · MESSAGE</span>
            <div className="flex items-center gap-1">
              <Button
                type="button"
                variant="ghost"
                size="icon"
                className="h-8 w-8"
                aria-label="贴纸"
                title="贴纸"
                onClick={() => setStickerOpen((open) => !open)}
                disabled={sending || iAmMuted}
              >
                <Smile className="h-4 w-4" />
              </Button>
              <Button
                type="button"
                variant="ghost"
                size="icon"
                className="h-8 w-8"
                aria-label={recorder.recording ? '停止录音' : '语音消息'}
                title={recorder.recording ? '停止录音' : '语音消息（最长 60 秒）'}
                onClick={() => (recorder.recording ? recorder.stop() : recorder.start())}
                disabled={sending || iAmMuted}
              >
                <Mic className="h-4 w-4" />
              </Button>
              <Button
                type="button"
                variant="ghost"
                size="icon"
                className="h-8 w-8"
                aria-label="附件"
                title="附件"
                onClick={() => fileRef.current?.click()}
                disabled={sending || iAmMuted}
              >
                <Paperclip className="h-4 w-4" />
              </Button>
              <input
                ref={fileRef}
                type="file"
                accept="image/jpeg,image/png,image/gif,image/webp,.pdf,.txt,.zip"
                className="hidden"
                onChange={(e) => {
                  const file = e.target.files?.[0];
                  e.target.value = '';
                  if (file) handleFile(file);
                }}
              />
            </div>
          </div>

          {stickerOpen && (
            <div className="relative mb-3">
              <StickerPanel
                onPick={(content, type) => {
                  setStickerOpen(false);
                  handleSticker(content, type);
                }}
                onClose={() => setStickerOpen(false)}
              />
            </div>
          )}

          {recorder.recording && (
            <div className="mb-3 flex items-center justify-between border border-border bg-muted/40 px-4 py-2">
              <span className="flex items-center gap-2 text-[13px]">
                <span aria-hidden className="h-2 w-2 animate-pulse rounded-full bg-destructive" />
                录音中 · <span className="mono-num">{recorder.seconds}s</span>
                <span className="text-[12px] text-muted-foreground">最长 60 秒</span>
              </span>
              <span className="flex items-center gap-2">
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  className="h-7 rounded-none px-2 text-[12px]"
                  onClick={recorder.cancel}
                >
                  <X className="mr-1 h-3 w-3" />
                  取消
                </Button>
                <Button
                  type="button"
                  size="sm"
                  className="h-7 rounded-none px-3 text-[12px]"
                  onClick={recorder.stop}
                >
                  <Square className="mr-1 h-3 w-3" />
                  停止并发送
                </Button>
              </span>
            </div>
          )}
          {recorder.error && !recorder.recording && (
            <p className="mb-2 text-[12px] text-destructive">{recorder.error}</p>
          )}

          {mentionActive && (
            <div className="mb-2 border border-border bg-background shadow-lg">
              <ul className="max-h-[180px] overflow-y-auto">
                {mentionCandidates.map((m) => (
                  <li key={m.userId}>
                    <button
                      type="button"
                      className="flex w-full items-center gap-2 px-3 py-2 text-left text-[13px] hover:bg-muted/40"
                      onClick={() => pickMention(m.nickname || m.username || '')}
                    >
                      <span className="truncate">{m.nickname || m.username}</span>
                      {m.muted && (
                        <span className="text-[12px] text-muted-foreground">已禁言</span>
                      )}
                    </button>
                  </li>
                ))}
                <li>
                  <button
                    type="button"
                    className="flex w-full items-center gap-2 px-3 py-2 text-left text-[13px] hover:bg-muted/40"
                    onClick={() => pickMention(ALL_LABEL)}
                  >
                    <span className="truncate font-medium">{ALL_LABEL}</span>
                    <span className="text-[12px] text-muted-foreground">通知所有人</span>
                  </button>
                </li>
              </ul>
            </div>
          )}

          {quoteTarget && (
            <div className="mb-2 flex items-center justify-between gap-2 border-l-2 border-foreground bg-muted/40 px-3 py-2">
              <div className="min-w-0">
                <p className="label-mono text-[12px] text-muted-foreground">引用回复</p>
                <p className="truncate text-[12.5px]">
                  {quoteTarget.senderName || '消息'}：{previewText(quoteTarget)}
                </p>
              </div>
              <button
                type="button"
                aria-label="取消引用"
                className="shrink-0 text-muted-foreground hover:text-foreground"
                onClick={() => setQuoteTarget(null)}
              >
                <X className="h-3.5 w-3.5" />
              </button>
            </div>
          )}

          <div className="flex items-end gap-3">
            <Textarea
              ref={textareaRef}
              value={input}
              onChange={(e) => {
                setInput(e.target.value);
                notifyTyping(e.target.value);
              }}
              onKeyDown={handleKeyDown}
              placeholder={
                iAmMuted ? '已被群主禁言，暂时无法发言' : '输入消息... (Shift+Enter换行，Enter发送)'
              }
              className="max-h-[140px] min-h-[64px] flex-1 resize-none rounded-none border-border bg-background text-[13px] shadow-none"
              disabled={sending || iAmMuted}
            />
            <Button
              onClick={handleSend}
              disabled={!input.trim() || sending || iAmMuted}
              className="h-10 w-24 shrink-0"
            >
              {sending ? (
                <Loader2 className="h-4 w-4 animate-spin" />
              ) : (
                <>
                  <Send className="h-4 w-4" />
                  发送
                </>
              )}
            </Button>
          </div>
          <p className="label-mono mt-2 text-[12px]">ENTER 发送 · SHIFT+ENTER 换行</p>
        </div>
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
          groupId={gId}
          open={manageOpen}
          onOpenChange={setManageOpen}
          selfId={user!.userId}
          onChanged={reloadGroup}
          onLeft={() => navigate('/apps/social/messages')}
        />
      )}
    </PageBody>
  );
}
