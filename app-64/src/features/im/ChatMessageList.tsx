/**
 * IM 消息流渲染：气泡形态、引用快照、撤回/已读标记与消息操作按钮。
 * 职责边界：只做展示与回调上抛；搜索定位高亮、滚动与下载失败提示由 ChatThread 负责。
 */
import { Fragment } from 'react';
import { FileText, Forward, Reply, Undo2 } from 'lucide-react';
import { Avatar, AvatarFallback } from '@/components/ui/avatar';
import { Button } from '@/components/ui/button';
import type { GroupMemberDTO, MessageDTO } from '@/types/database';
import { useAttachmentObjectUrl } from './attachmentBlob';
import { canRecall } from './messageMerge';
import { isSticker, stickerSrc } from './stickers';
import { StickerImage, VoiceBubble } from './mediaBubbles';

interface ChatMessageListProps {
  messages: MessageDTO[];
  userId?: number;
  username?: string;
  isGroup: boolean;
  members: GroupMemberDTO[];
  friendName?: string;
  /** 搜索定位命中的消息 id，命中行短暂高亮 */
  highlightId: number;
  onRecall: (message: MessageDTO) => void;
  onQuote: (message: MessageDTO) => void;
  onForward: (message: MessageDTO) => void;
  onSaveFile: (message: MessageDTO) => void;
}

/** 日期分割标签：今天/昨天/月日（跨年补年份），跨天消息之间插入分割线 */
function formatDay(value: string) {
  const date = new Date(value);
  const today = new Date();
  const yesterday = new Date();
  yesterday.setDate(today.getDate() - 1);
  if (date.toDateString() === today.toDateString()) return '今天';
  if (date.toDateString() === yesterday.toDateString()) return '昨天';
  return date.toLocaleDateString('zh-CN', {
    year: date.getFullYear() === today.getFullYear() ? undefined : 'numeric',
    month: 'long',
    day: 'numeric',
  });
}

function ChatImage({ attachmentId }: { attachmentId: string }) {
  const url = useAttachmentObjectUrl(attachmentId);
  if (!url) return <span className="text-sm text-muted-foreground">图片加载中</span>;
  return <img src={url} alt="聊天图片" className="max-h-48 max-w-full rounded-[2px]" />;
}

export function ChatMessageList({
  messages,
  userId,
  username,
  isGroup,
  members,
  friendName,
  highlightId,
  onRecall,
  onQuote,
  onForward,
  onSaveFile,
}: ChatMessageListProps) {
  if (messages.length === 0) {
    return (
      <div className="border-y border-border py-10 text-center">
        <p className="label-mono text-[12px]">还没有消息 · NO MESSAGE</p>
        <p className="mt-2 text-[13px] text-muted-foreground">发送第一条消息开始聊天吧。</p>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      {messages.map((message, index) => {
        const isMe = message.senderId === userId;
        const previous = messages[index - 1];
        const showDay =
          !previous ||
          new Date(previous.sendTime).toDateString() !== new Date(message.sendTime).toDateString();
        const senderName = isMe
          ? (username || '我')
          : (message.senderName ||
            (isGroup
              ? members.find((m) => m.userId === message.senderId)?.username
              : (friendName ?? '对方')) ||
            '对方');
        const rowHighlighted = highlightId === message.id;
        return (
          <Fragment key={message.clientMsgId || message.id}>
            {showDay && (
              <div className="flex items-center gap-3">
                <span className="h-px flex-1 bg-border" aria-hidden />
                <span className="label-mono text-[12px] text-muted-foreground">
                  {formatDay(message.sendTime)}
                </span>
                <span className="h-px flex-1 bg-border" aria-hidden />
              </div>
            )}
          <div
            data-mid={message.id > 0 ? message.id : undefined}
            className={`group -mx-2 flex gap-3 rounded-[2px] px-2 py-1 transition-colors ${
              isMe ? 'flex-row-reverse' : 'flex-row'
            } ${rowHighlighted ? 'bg-accent/20' : ''}`}
          >
            <Avatar className="h-8 w-8 shrink-0">
              <AvatarFallback
                className={isMe ? 'bg-foreground text-[12px] text-background' : 'bg-muted text-[12px]'}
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
                <span className="label-mono text-[12px] text-muted-foreground">{senderName}</span>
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
                    <img src={stickerSrc(message.content)} alt={message.content} className="h-16 w-16" />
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
                    onClick={() => onSaveFile(message)}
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
                {userId !== undefined && canRecall(message, userId) && (
                  <Button
                    variant="ghost"
                    size="sm"
                    className="h-6 px-1.5 text-[12px] text-muted-foreground"
                    onClick={() => onRecall(message)}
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
                      onClick={() => onQuote(message)}
                    >
                      <Reply className="mr-0.5 h-3 w-3" />
                      引用
                    </Button>
                    <Button
                      variant="ghost"
                      size="sm"
                      className="h-6 px-1.5 text-[12px] text-muted-foreground opacity-100 transition-opacity hover:text-foreground focus-visible:opacity-100 sm:opacity-0 sm:group-hover:opacity-100"
                      onClick={() => onForward(message)}
                    >
                      <Forward className="mr-0.5 h-3 w-3" />
                      转发
                    </Button>
                  </>
                )}
              </div>
            </div>
          </div>
          </Fragment>
        );
      })}
    </div>
  );
}
