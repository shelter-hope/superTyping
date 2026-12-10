/**
 * aichat 聊天面板（展示组件）：历史消息流 + 输入区。
 * 职责边界：只渲染传入状态与回调；发送编排、乐观上屏在 useConversationMessages。
 * 视觉沿用原 AI 助手界面风格（方角、label-mono、accent 点），不引入新设计语言。
 */
import { useEffect, useRef, useState } from 'react';
import { Loader2, ArrowLeft } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { ScrollArea } from '@/components/ui/scroll-area';
import { Textarea } from '@/components/ui/textarea';
import { FAILED_REPLY_TEXT, SUGGESTIONS } from './format';
import type { ChatViewMessage } from './useConversationMessages';

interface ChatPanelProps {
  title: string;
  /** 头部副标题；教练页用于说明模型能力，聊天页不传 */
  description?: string;
  messages: ChatViewMessage[];
  loading: boolean;
  loadError: string | null;
  sending: boolean;
  sendError: string | null;
  onSend: (text: string) => void;
  onRetryLoad: () => void;
  /** 单会话模式（教练页）清空当前对话；多会话模式由会话列表承担，不传 */
  onClear?: () => void;
  /** 窄屏单栏下返回会话列表；宽屏两栏并存时不需要传入 */
  onBack?: () => void;
}

function stamp(value?: string) {
  if (!value) return '';
  const time = new Date(value);
  return Number.isNaN(time.getTime()) ? '' : time.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' });
}

export function ChatPanel({ title, description, messages, loading, loadError, sending, sendError, onSend, onRetryLoad, onClear, onBack }: ChatPanelProps) {
  const [input, setInput] = useState('');
  const scrollRef = useRef<HTMLDivElement>(null);
  const textareaRef = useRef<HTMLTextAreaElement>(null);

  // 消息流自动滚底：数量变化即滚动（乐观上屏/回复到达都触发）
  useEffect(() => {
    if (scrollRef.current) {
      scrollRef.current.scrollTop = scrollRef.current.scrollHeight;
    }
  }, [messages]);

  // 发送完成后回到输入框（loading 翻转时机即发送结束）
  useEffect(() => {
    if (!sending && textareaRef.current) {
      textareaRef.current.focus();
    }
  }, [sending]);

  const handleSend = () => {
    const text = input.trim();
    if (!text || sending) return;
    setInput('');
    onSend(text);
  };

  const handleKeyDown = (event: React.KeyboardEvent<HTMLTextAreaElement>) => {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      handleSend();
    }
  };

  return (
    <section aria-label="聊天窗口" className="flex min-h-0 flex-1 flex-col">
      <header className="flex items-center gap-3 border-b border-border px-4 py-3">
        {onBack ? (
          <Button variant="ghost" size="sm" onClick={onBack} className="-ml-2 gap-1 px-2 md:hidden">
            <ArrowLeft className="size-4" aria-hidden />
            会话
          </Button>
        ) : null}
        <span className="status-light" aria-hidden />
        <h2 className="truncate font-serif text-lg leading-none">{title}</h2>
        {description ? (
          <span className="hidden truncate text-[12px] text-muted-foreground sm:block">{description}</span>
        ) : null}
        {onClear && messages.length > 0 ? (
          <Button
            variant="ghost"
            size="sm"
            onClick={onClear}
            disabled={sending}
            className="ml-auto shrink-0 text-muted-foreground hover:text-destructive"
          >
            清空会话
          </Button>
        ) : null}
      </header>

      <ScrollArea className="min-h-0 flex-1" ref={scrollRef}>
        <div className="space-y-6 px-4 py-5">
          {loading ? (
            <p className="flex items-center gap-2 text-[13px] text-muted-foreground">
              <Loader2 className="size-4 animate-spin" aria-hidden />
              消息加载中…
            </p>
          ) : loadError ? (
            <div>
              <p role="alert" className="text-[13px] text-destructive">{loadError}</p>
              <Button variant="ghost" size="sm" onClick={onRetryLoad} className="mt-2">
                重试
              </Button>
            </div>
          ) : messages.length === 0 ? (
            <div className="py-6">
              <p className="label-mono text-muted-foreground">可以这样问 · PROMPTS</p>
              <div className="mt-3 divide-y divide-border border-t border-border">
                {SUGGESTIONS.map((question) => (
                  <button
                    key={question}
                    type="button"
                    onClick={() => setInput(question)}
                    className="block w-full py-3 text-left text-[13px] text-muted-foreground transition-colors hover:text-foreground"
                  >
                    {question}
                  </button>
                ))}
              </div>
            </div>
          ) : null}

          {messages.map((message) =>
            message.messageRole === 1 ? (
              <div key={message.messageId} className="flex justify-end">
                <div className="max-w-[85%] border border-border bg-muted px-4 py-3">
                  <p className="whitespace-pre-wrap break-words text-[13px] leading-6">{message.content}</p>
                  <p className="label-mono mt-2 text-muted-foreground">{stamp(message.sendTime)}</p>
                </div>
              </div>
            ) : (
              <div key={message.messageId} className="flex gap-3">
                <span className="mt-[7px] shrink-0 text-[12px] leading-none text-accent" aria-hidden>●</span>
                <div className="max-w-[85%]">
                  {message.settled === false ? (
                    <p className="label-mono text-muted-foreground">思考中 · THINKING</p>
                  ) : message.success === false ? (
                    <p className="text-[13px] text-destructive">{FAILED_REPLY_TEXT}</p>
                  ) : (
                    <p className="whitespace-pre-wrap break-words text-[13px] leading-7">{message.content}</p>
                  )}
                  <p className="label-mono mt-2 text-muted-foreground">{stamp(message.sendTime)}</p>
                </div>
              </div>
            )
          )}
        </div>
      </ScrollArea>

      <div className="border-t border-border p-4">
        {sendError && (
          <p role="alert" className="mb-2 text-[13px] text-destructive">{sendError}</p>
        )}
        <div className="flex items-end gap-3">
          <Textarea
            ref={textareaRef}
            value={input}
            onChange={(event) => setInput(event.target.value)}
            onKeyDown={handleKeyDown}
            placeholder="问点什么…（Enter 发送，Shift+Enter 换行）"
            aria-label="消息输入框"
            className="max-h-[160px] min-h-[64px] resize-none"
            disabled={sending}
          />
          <Button onClick={handleSend} disabled={!input.trim() || sending} className="h-10 shrink-0 px-5">
            发送
          </Button>
        </div>
        <div className="mt-2 flex items-center justify-between gap-4">
          <span className="label-mono text-muted-foreground">Enter 发送 · Shift+Enter 换行</span>
          <span className="label-mono text-muted-foreground">结论仅供参考</span>
        </div>
      </div>
    </section>
  );
}
